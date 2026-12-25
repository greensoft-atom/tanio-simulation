package io.tanio.lobby.guild.application;

import io.tanio.common.data.GameDay;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.game.data.GameData;
import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.data.RuleSet;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildChallenge;
import io.tanio.lobby.guild.domain.GuildChallengeRepository;
import io.tanio.lobby.guild.domain.GuildChallengeStatus;
import io.tanio.lobby.guild.domain.GuildMatch;
import io.tanio.lobby.guild.domain.GuildMatchKind;
import io.tanio.lobby.guild.domain.GuildMatchPlayer;
import io.tanio.lobby.guild.domain.GuildMatchPlayerRepository;
import io.tanio.lobby.guild.domain.GuildMatchRepository;
import io.tanio.lobby.guild.domain.GuildMatchSide;
import io.tanio.lobby.guild.domain.GuildMatchSideRepository;
import io.tanio.lobby.guild.domain.GuildMatchStatus;
import io.tanio.lobby.guild.domain.GuildMember;
import io.tanio.lobby.guild.domain.StatPolicy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The life of a guild match in the lobby (guild-battles.md §7, D165, D175): made CREATED with its sides and starters after the checks
 * of the database, RESERVED when its room is open, and ended by its result ({@link GuildWarResults}), the timeout or an admin. Every
 * change locks the match row first, so it ends only once.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GuildMatches {

    private static final List<GuildMatchStatus> OPEN = Arrays.asList(GuildMatchStatus.CREATED, GuildMatchStatus.RESERVED);

    private final Guilds guilds;
    private final GuildMatchRepository matches;
    private final GuildMatchSideRepository sides;
    private final GuildMatchPlayerRepository players;
    private final GuildChallengeRepository challenges;
    private final GuildRatings ratings;
    private final GuildSettings guildSettings;
    private final GuildWarSettings settings;
    private final GameData gameData;
    private final GameDay gameDay;
    private final Transactions transactions;

    /** One side of a new guild match: its guild and its starters. */
    @Value
    public static class Side {
        long guildId;
        List<Long> accountIds;
    }

    /** A stored guild match: what its room and its tickets need. The sides in team order (Blue, Red, Green, Purple). */
    @Value
    public static class Created {
        long guildMatchId;
        boolean friendly;
        RuleSet ruleSet;
        StatPolicy statPolicy;
        List<Side> sides;

        public boolean isEqualStats() {
            return statPolicy == StatPolicy.EQUAL;
        }
    }

    /** A game of a tournament (D186): its slot of the bracket, the game of the slot, and how it is played. */
    @Value
    public static class ContestGame {
        long contestId;
        int round;
        int slot;
        /** 1, or 1 to 3 in the best-of-3 final. */
        int gameNo;
        int playersPerSide;
        RuleSet ruleSet;
        StatPolicy statPolicy;
    }

    /** Where the open guild match of a starter is played, and how its tickets are signed. */
    @Value
    public static class Room {
        long guildMatchId;
        Mode mode;
        int node;
        String roomId;
        StatPolicy statPolicy;

        public boolean isIn(int node, String roomId) {
            return this.node == node && this.roomId.equals(roomId);
        }

        public boolean isEqualStats() {
            return statPolicy == StatPolicy.EQUAL;
        }
    }

    /**
     * Stores a new guild match (CREATED) after the checks of the database, under the locks of its guilds: all active, every starter a
     * member of its side's guild for guild.treasury-member-hours. A ranked war is rated (and may pay) while the two guilds had fewer
     * than guild-war.rated-per-pair rated wars this game day; a clash is never rated and may pay (D179). An accepted challenge
     * becomes ACCEPTED in the same transaction, and gives the match its rule set and stat policy (D183); the others play their mode's
     * own rule set with NORMAL stats.
     *
     * @param mode        GUILD_WAR (2 sides) or GUILD_CLASH (3 or 4)
     * @param sides       Blue first: the squad that waited longest, or the guild that challenged
     * @param challengeId the challenge that the second side accepts (CHALLENGE), else null (RANKED or CLASH)
     * @throws GuildWarNotReady with the starters that can't play
     * @throws ApiException     GUILD_CHALLENGE_GONE
     */
    public Created create(Mode mode, List<Side> sides, Long challengeId) {
        GuildMatchKind kind = mode == Mode.GUILD_CLASH ? GuildMatchKind.CLASH
                : challengeId == null ? GuildMatchKind.RANKED : GuildMatchKind.CHALLENGE;
        if (sides.size() < mode.fewestSides() || sides.size() > mode.teams() || kind == GuildMatchKind.CLASH && challengeId != null) {
            throw new IllegalArgumentException(sides.size() + " sides for " + mode + (challengeId == null ? "" : ", a challenge"));
        }
        return transactions.run(() -> {
            Instant now = guilds.now();
            lockSides(sides);
            checkNoOpenMatch(sides);
            checkMembers(sides, now);
            GuildChallenge challenge = challengeId == null ? null : challenge(challengeId, sides, now);
            RuleSet ruleSet = challenge == null ? RuleSet.defaultOf(mode) : challenge.getRuleSet();
            StatPolicy statPolicy = challenge == null ? StatPolicy.NORMAL : challenge.getStatPolicy();
            boolean rated = kind == GuildMatchKind.RANKED && matches.ratedWarsSince(sides.get(0).getGuildId(), sides.get(1).getGuildId(),
                    gameDay.start(gameDay.of(now))) < settings.ratedPerPair();
            boolean paid = rated || kind == GuildMatchKind.CLASH;
            GuildMatch match = matches.saveAndFlush(GuildMatch.created(kind, sides.get(0).getAccountIds().size(), ruleSet, statPolicy,
                    rated, paid, now.plusSeconds(matchSeconds(mode)), now));
            saveSides(match, sides, now);
            if (challenge != null) {
                challenge.accepted(match.getId());
            }
            log.info("Guild match {} ({}, {} sides of {}, {} {}, {}) made: guilds {}", match.getId(), kind, sides.size(),
                    match.getPlayersPerSide(), ruleSet, statPolicy, rated ? "rated" : paid ? "paid" : "not rated",
                    sides.stream().map(Side::getGuildId).collect(Collectors.toList()));
            return new Created(match.getId(), match.isFriendly(), ruleSet, statPolicy, sides);
        });
    }

    /**
     * Stores a game of a tournament (D186): CONTEST, never rated and never paid, with the tournament's size, rule set and stat policy;
     * the same checks as {@link #create}. In the caller's transaction, which holds the tournament's lock (the contest is locked
     * before the guilds). Its attempt is one more than the game had: a start that failed, or an admin's replay.
     *
     * @param sides side A of the slot first (Blue): each guild with its ready starters
     * @throws GuildWarNotReady with the starters that can't play
     */
    public Created createForContest(ContestGame game, List<Side> sides) {
        if (sides.size() != 2) {
            throw new IllegalArgumentException(sides.size() + " sides for a tournament game");
        }
        return transactions.run(() -> {
            Instant now = guilds.now();
            lockSides(sides);
            checkNoOpenMatch(sides); // a war it started before the check-in may still play; an earlier attempt of the game is over
            checkMembers(sides, now);
            int attempt = (int) matches.countByContestIdAndBracketRoundAndBracketSlotAndGameNo(game.getContestId(), game.getRound(),
                    game.getSlot(), game.getGameNo()) + 1;
            GuildMatch match = GuildMatch.created(GuildMatchKind.CONTEST, game.getPlayersPerSide(), game.getRuleSet(),
                    game.getStatPolicy(), false, false, now.plusSeconds(matchSeconds(Mode.GUILD_WAR)), now);
            match.inContest(game.getContestId(), game.getRound(), game.getSlot(), game.getGameNo(), attempt);
            matches.saveAndFlush(match);
            saveSides(match, sides, now);
            log.info("Guild match {} (CONTEST {}, round {} slot {} game {} attempt {}, {} {}) made: guilds {}", match.getId(),
                    game.getContestId(), game.getRound(), game.getSlot(), game.getGameNo(), attempt, game.getRuleSet(),
                    game.getStatPolicy(), sides.stream().map(Side::getGuildId).collect(Collectors.toList()));
            return new Created(match.getId(), false, game.getRuleSet(), game.getStatPolicy(), sides);
        });
    }

    /** In id order, as every guild change: no deadlock. */
    private void lockSides(List<Side> sides) {
        for (Long guildId : new TreeSet<>(sides.stream().map(Side::getGuildId).collect(Collectors.toList()))) {
            Optional<Guild> guild = guilds.guilds.lockById(guildId).filter(Guild::isActive);
            if (!guild.isPresent()) {
                throw new GuildWarNotReady(accountsOf(sides, guildId), "The guild " + guildId + " is gone");
            }
        }
    }

    /** The sides in team order with the rating of now, and their starters. */
    private void saveSides(GuildMatch match, List<Side> list, Instant now) {
        for (int i = 0; i < list.size(); i++) {
            Side side = list.get(i);
            int team = i + 1;
            int rating = ratings.of(side.getGuildId(), ratings.season(now));
            sides.save(GuildMatchSide.of(match.getId(), team, side.getGuildId(), rating));
            for (Long account : side.getAccountIds()) {
                players.save(GuildMatchPlayer.of(match.getId(), account, team));
            }
        }
    }

    /**
     * The room is open (D174): RESERVED, before any ticket is signed.
     *
     * @return false if the match ended meanwhile (an admin voided it): nobody gets a ticket, and the room ends its match itself
     */
    public boolean reserved(long guildMatchId, int node, String roomId) {
        return transactions.run(() -> {
            GuildMatch match = matches.lockById(guildMatchId).orElseThrow(IllegalStateException::new);
            if (match.getStatus() != GuildMatchStatus.CREATED) {
                return false;
            }
            match.reserved(node, roomId, guilds.now());
            return true;
        });
    }

    /**
     * The start failed before any starter got its ticket: VOID, with NO_ROOM when no node opened the room, else START_FAILED. The
     * accepted challenge may be started again while it may be played (OPEN, or AGREED at a time); not when an admin ended the match
     * meanwhile.
     *
     * @return false if it had ended (an admin voided it)
     */
    public boolean notStarted(long guildMatchId, boolean noRoom) {
        return transactions.run(() -> {
            GuildMatch match = matches.lockById(guildMatchId).orElseThrow(IllegalStateException::new);
            if (!match.getStatus().isOpen()) {
                return false; // an admin ended it: its challenge stays ACCEPTED with it
            }
            match.voided(null, noRoom ? GuildMatch.NO_ROOM : GuildMatch.START_FAILED, guilds.now());
            for (GuildChallenge challenge : challenges.findByGuildMatchId(guildMatchId)) {
                challenges.lockById(challenge.getId()).filter(c -> c.getStatus() == GuildChallengeStatus.ACCEPTED)
                        .ifPresent(GuildChallenge::reopened);
            }
            return true;
        });
    }

    /** @throws ApiException GUILD_IN_TOURNAMENT for a guild that checked in to a tournament and isn't out (D186) */
    public void checkFree(long guildId) {
        transactions.run(() -> guilds.guilds.findById(guildId).ifPresent(g -> Guilds.checkNotInTournament(g, guilds.now())));
    }

    /** The guild's rating now (D182): 1,000 before its first rated war. */
    public int ratingOf(long guildId) {
        return transactions.run(() -> ratings.of(guildId, ratings.season(guilds.now())));
    }

    /** For /play: the room of the open guild match of a starter who dropped out (D165(4)), and its stat policy (D183). */
    public Optional<Room> roomOf(long accountId) {
        return transactions.run(() -> matches.openOf(accountId))
                .filter(m -> m.getNode() != null && m.getRoomId() != null)
                .map(m -> new Room(m.getId(), m.mode(), m.getNode(), m.getRoomId(), m.getStatPolicy()));
    }

    /**
     * An admin ends an open guild match: VOID (ADMIN), without rewards. A later result changes nothing in the lobby. In the caller's
     * transaction, with its audit row.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public GuildMatchInfo voidByAdmin(long guildMatchId) {
        GuildMatch match = matches.lockById(guildMatchId).orElseThrow(GuildMatches::notFound);
        if (!match.getStatus().isOpen()) {
            throw new ApiException(HttpStatus.CONFLICT, "GUILD_MATCH_ENDED", "The guild match " + guildMatchId + " has ended: "
                    + match.getStatus());
        }
        match.voided(null, GuildMatch.ADMIN, guilds.now());
        guilds.matchEnded(guildMatchId, guildIdsOf(guildMatchId));
        return info(match);
    }

    /**
     * A tournament's open games end as VOID (ADMIN), without rewards (D186): those of one slot (an admin decides it or plays it
     * again), or with round null all of them (its cancel). In the caller's transaction, after the tournament's lock; each is locked
     * before it is read, so a game that a result ended meanwhile keeps its result.
     *
     * @return the guild matches it voided
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Long> voidContestGames(long contestId, Integer round, int slot) {
        List<Long> open = round == null ? matches.idsOfContest(contestId, OPEN) : matches.idsOfSlot(contestId, round, slot, OPEN);
        List<Long> voided = new ArrayList<>();
        for (Long id : open) {
            GuildMatch match = matches.lockById(id).orElseThrow(IllegalStateException::new);
            if (match.getStatus().isOpen()) {
                match.voided(null, GuildMatch.ADMIN, guilds.now());
                guilds.matchEnded(id, guildIdsOf(id));
                voided.add(id);
            }
        }
        return voided;
    }

    /** Every minute: the open guild matches 10 minutes after their deadline are VOID (TIMEOUT). */
    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    void everyMinute() {
        try {
            endLate();
        } catch (RuntimeException e) {
            log.warn("Guild matches: the timeout failed, the next minute tries again: {}", e.toString());
        }
    }

    /** @return the guild matches that the timeout ended */
    public int endLate() {
        Instant now = guilds.now();
        List<GuildMatch> late = transactions.run(() -> matches.findByStatusInAndDeadlineAtBeforeOrderById(OPEN,
                now.minus(GuildWarSettings.TIMEOUT_AFTER), PageRequest.of(0, 100)));
        int ended = 0;
        for (GuildMatch m : late) {
            boolean voided = transactions.run(() -> {
                GuildMatch match = matches.lockById(m.getId()).orElseThrow(IllegalStateException::new);
                if (!match.getStatus().isOpen()) {
                    return false; // its result came meanwhile
                }
                match.voided(null, GuildMatch.TIMEOUT, now);
                guilds.matchEnded(match.getId(), guildIdsOf(match.getId()));
                return true;
            });
            if (voided) {
                ended++;
                log.warn("Guild match {} is VOID: no result 10 min after its deadline {} (node {}, room {})", m.getId(), m.getDeadlineAt(),
                        m.getNode(), m.getRoomId());
            }
        }
        return ended;
    }

    /** For a member: the guild matches of my guild, newest first, without their node and room. */
    public PageResponse<GuildMatchInfo> mine(long me, PageQuery page) {
        long guildId = transactions.run(() -> guilds.members.findById(me).map(GuildMember::getGuildId).orElseThrow(Guilds::none));
        return ofGuild(guildId, page, false);
    }

    // ---------------------------------------------------------------- for the admin

    /** The guild matches of a guild, newest first. */
    public PageResponse<GuildMatchInfo> ofGuild(long guildId, PageQuery page) {
        return ofGuild(guildId, page, true);
    }

    private PageResponse<GuildMatchInfo> ofGuild(long guildId, PageQuery page, boolean forAdmin) {
        return transactions.run(() -> {
            List<GuildMatch> rows = matches.ofGuild(guildId, page.beforeId(), page.rowsToRead());
            List<Long> ids = rows.stream().map(GuildMatch::getId).collect(Collectors.toList());
            Map<Long, List<GuildMatchSide>> sidesOf = sides.findByGuildMatchIdInOrderByGuildMatchIdAscTeamAsc(ids).stream()
                    .collect(Collectors.groupingBy(GuildMatchSide::getGuildMatchId));
            Map<Long, Guild> found = guildsOf(sidesOf.values().stream().flatMap(List::stream).collect(Collectors.toList()));
            return page.answer(rows, m -> {
                GuildMatchInfo info = GuildMatchInfo.of(m, sideInfos(sidesOf.getOrDefault(m.getId(), Collections.emptyList()), found),
                        null);
                return forAdmin ? info : info.withoutRoom();
            }, GuildMatch::getId);
        });
    }

    /** One guild match with its sides and starters. */
    public GuildMatchInfo details(long guildMatchId) {
        return transactions.run(() -> {
            GuildMatch m = matches.findById(guildMatchId).orElseThrow(GuildMatches::notFound);
            return info(m);
        });
    }

    GuildMatchInfo info(GuildMatch m) {
        List<GuildMatchSide> list = sides.findByGuildMatchIdOrderByTeam(m.getId());
        List<GuildMatchInfo.PlayerInfo> starters = players.findByGuildMatchIdOrderByTeamAscAccountIdAsc(m.getId()).stream()
                .map(GuildMatchInfo.PlayerInfo::of).collect(Collectors.toList());
        return GuildMatchInfo.of(m, sideInfos(list, guildsOf(list)), starters);
    }

    private Map<Long, Guild> guildsOf(List<GuildMatchSide> list) {
        Set<Long> ids = list.stream().map(GuildMatchSide::getGuildId).collect(Collectors.toSet());
        return guilds.guilds.findAllById(ids).stream().collect(Collectors.toMap(Guild::getId, Function.identity()));
    }

    private static List<GuildMatchInfo.SideInfo> sideInfos(List<GuildMatchSide> list, Map<Long, Guild> found) {
        return list.stream().map(s -> GuildMatchInfo.SideInfo.of(s, GuildChallenges.badge(found, s.getGuildId())))
                .collect(Collectors.toList());
    }

    List<Long> guildIdsOf(long guildMatchId) {
        return sides.findByGuildMatchIdOrderByTeam(guildMatchId).stream().map(GuildMatchSide::getGuildId).collect(Collectors.toList());
    }

    /** The start, the warm-up, the time limit, the overtime and the end screen of a room of the mode. */
    private long matchSeconds(Mode mode) {
        ModeRules rules = gameData.mode(mode);
        ModeRules.Match match = rules.getMatch();
        return (long) rules.getGuildMatch().getWarmUpSeconds() + match.getTimeLimitSeconds() + match.getOvertimeSeconds()
                + match.getIntermissionSeconds();
    }

    private void checkMembers(List<Side> sides, Instant now) {
        Instant joinedBy = now.minus(guildSettings.treasuryMemberTime());
        List<Long> notReady = new ArrayList<>();
        for (Side side : sides) {
            Set<Long> members = guilds.members.findByGuildIdAndAccountIdIn(side.getGuildId(), side.getAccountIds()).stream()
                    .filter(m -> !m.getJoinedAt().isAfter(joinedBy)).map(GuildMember::getAccountId).collect(Collectors.toSet());
            side.getAccountIds().stream().filter(a -> !members.contains(a)).forEach(notReady::add);
        }
        if (!notReady.isEmpty()) {
            throw new GuildWarNotReady(notReady, "Every starter must be a member of its guild for "
                    + guildSettings.treasuryMemberTime().toHours() + " h");
        }
    }

    /** The challenge of the first side to the second, of their size, that may be played now. */
    private GuildChallenge challenge(long challengeId, List<Side> sides, Instant now) {
        GuildChallenge c = challenges.lockById(challengeId).orElse(null);
        if (c == null || !c.isPlayable(now) || c.getFromGuildId() != sides.get(0).getGuildId()
                || c.getToGuildId() != sides.get(1).getGuildId() || c.getPlayersPerSide() != sides.get(0).getAccountIds().size()) {
            throw GuildChallenges.gone();
        }
        return c;
    }

    /**
     * One open guild match per guild: a squad closed while it played, and a new one of the guild started (the guild row is locked,
     * so two starts of a guild come one after the other). Tournament games too: a war started before the check-in may still play;
     * the tournament's own open game is VOID before a decide or a replay stores another.
     */
    private void checkNoOpenMatch(List<Side> sides) {
        List<Long> ids = sides.stream().map(Side::getGuildId).collect(Collectors.toList());
        for (Number busy : matches.guildsWithOpenMatch(ids)) {
            throw new GuildWarNotReady(accountsOf(sides, busy.longValue()), "The guild " + busy + " plays a guild match already");
        }
    }

    private static List<Long> accountsOf(List<Side> sides, long guildId) {
        return sides.stream().filter(s -> s.getGuildId() == guildId).flatMap(s -> s.getAccountIds().stream()).collect(Collectors.toList());
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "GUILD_MATCH_NOT_FOUND", "There's no such guild match");
    }
}
