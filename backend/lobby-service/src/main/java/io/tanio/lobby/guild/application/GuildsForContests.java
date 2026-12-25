package io.tanio.lobby.guild.application;

import io.tanio.common.error.ApiException;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildMatch;
import io.tanio.lobby.guild.domain.GuildMatchRepository;
import io.tanio.lobby.guild.domain.GuildMatchSide;
import io.tanio.lobby.guild.domain.GuildMatchSideRepository;
import io.tanio.lobby.guild.domain.GuildMatchStatus;
import io.tanio.lobby.guild.domain.GuildMember;
import io.tanio.lobby.guild.domain.GuildMemberRepository;
import io.tanio.lobby.guild.domain.GuildPoints;
import io.tanio.lobby.guild.domain.GuildPointsRepository;
import io.tanio.lobby.guild.domain.GuildRepository;
import io.tanio.lobby.guild.domain.GuildStatus;
import io.tanio.lobby.guild.domain.GuildTier;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * What the contests (module contest, D184 to D186) read of the guilds: the order of a season, the guild matches of a season, members,
 * badges, active guilds, ratings; in the caller's transaction if it has one. It writes only the tournament marks of a guild (its two
 * columns, {@link #enterTournament}, {@link #leaveTournament}, {@link #endTournament}) and takes the guild's lock for the counting of
 * points events ({@link #lockForPoints}); the treasury income is {@link GuildTreasury#contestPrize}.
 */
@Service
@RequiredArgsConstructor
public class GuildsForContests {

    private static final List<GuildMatchStatus> OPEN = Arrays.asList(GuildMatchStatus.CREATED, GuildMatchStatus.RESERVED);
    /** A guild of a running tournament is busy at least this far ahead. */
    static final Duration KEEP_BUSY = Duration.ofMinutes(60);
    /** ... and gets this much more each time, so the update writes only now and then. */
    static final Duration KEEP_STEP = Duration.ofMinutes(10);

    private final GuildPointsRepository points;
    private final GuildMatchRepository matches;
    private final GuildMatchSideRepository sides;
    private final GuildMemberRepository members;
    private final GuildRepository guilds;
    private final GuildRatings ratings;

    /** A guild's row of a season: its rating after its last rated war of the season, and its ranked wars in it. */
    @Value
    public static class SeasonRow {
        long guildId;
        int rating;
        int rankedWars;

        public GuildTier tier() {
            return GuildTier.of(rating);
        }
    }

    /**
     * The order of a season contest (guild-battles.md §5.1): the active guilds with a season rating and at least minWars ranked wars,
     * by the rating, then more ranked wars, then the guild id.
     *
     * @param limit 0: all
     */
    public List<SeasonRow> seasonOrder(String season, int minWars, int limit) {
        Pageable rows = limit == 0 ? Pageable.unpaged() : PageRequest.of(0, limit);
        return points.seasonOrder(season, minWars, rows).stream().map(GuildsForContests::row).collect(Collectors.toList());
    }

    /** The season rows of these guilds that exist (also of guilds that are gone), by guild id. */
    public Map<Long, SeasonRow> seasonRows(String season, Collection<Long> guildIds) {
        List<GuildPoints.Key> keys = guildIds.stream().map(id -> new GuildPoints.Key(id, season)).collect(Collectors.toList());
        return points.findAllById(keys).stream().filter(p -> p.getRating() != null).map(GuildsForContests::row)
                .collect(Collectors.toMap(SeasonRow::getGuildId, Function.identity()));
    }

    /** A rated guild match made before this moment is still open (CREATED or RESERVED): its result may still change a rating. */
    public boolean openRatedMatchMadeBefore(Instant moment) {
        return matches.existsByRatedTrueAndStatusInAndCreatedAtBefore(OPEN, moment);
    }

    /** The guild's starters who played a rated guild match that FINISHED in [from, to). */
    public List<Long> ratedPlayers(long guildId, Instant from, Instant to) {
        return matches.ratedPlayersOf(guildId, from, to).stream().map(Number::longValue).collect(Collectors.toList());
    }

    /**
     * For a points event (D185): locks the guild's row (as the guild exp does for the same life) and says whether the player's life
     * counts for it: an active guild of at least this level, and the player a member of it since joinedBy and still.
     */
    public boolean lockForPoints(long guildId, long accountId, Instant joinedBy, int minLevel) {
        Guild guild = guilds.lockById(guildId).filter(Guild::isActive).orElse(null);
        if (guild == null || guild.getLevel() < minLevel) {
            return false;
        }
        return members.findById(accountId).filter(m -> m.getGuildId() == guildId && !m.getJoinedAt().isAfter(joinedBy)).isPresent();
    }

    /** Which of these guilds are active. */
    public Set<Long> activeOf(Collection<Long> guildIds) {
        return guilds.findAllById(guildIds).stream().filter(Guild::isActive).map(Guild::getId).collect(Collectors.toSet());
    }

    /** A player's place in an active guild: the guild, whether they lead it (leader or a vice), its level. */
    @Value
    public static class Place {
        long guildId;
        boolean leads;
        int level;
    }

    public Optional<Place> placeOf(long accountId) {
        return members.findById(accountId).flatMap(m -> guilds.findById(m.getGuildId()).filter(Guild::isActive)
                .map(g -> new Place(g.getId(), m.getRole().leads(), g.getLevel())));
    }

    /** When these players joined the guild; one who isn't a member of it is missing. */
    public Map<Long, Instant> joinedAt(long guildId, Collection<Long> accountIds) {
        return members.findByGuildIdAndAccountIdIn(guildId, accountIds).stream()
                .collect(Collectors.toMap(GuildMember::getAccountId, GuildMember::getJoinedAt));
    }

    /** The ratings of these guilds in the season of this moment (D182): 1,000 before their first rated war. */
    public Map<Long, Integer> ratings(Collection<Long> guildIds, Instant at) {
        return ratings.of(guildIds, ratings.season(at));
    }

    /**
     * The check-in of a tournament (D186): it is busy in the tournament (no queue, no challenge) until it is out or this time. An
     * update of the two columns only (see {@link GuildRepository#enterTournament}). @return false for a guild that is gone
     * @throws ApiException GUILD_IN_TOURNAMENT if it checked in to another tournament that goes on
     */
    public boolean enterTournament(long guildId, long contestId, Instant until, Instant now) {
        if (guilds.enterTournament(guildId, contestId, until, now) == 1) {
            return true;
        }
        if (!guilds.statusOf(guildId).filter(GuildStatus.ACTIVE::equals).isPresent()) {
            return false;
        }
        Long other = guilds.tournamentIdOf(guildId).orElse(null);
        throw new ApiException(HttpStatus.CONFLICT, "GUILD_IN_TOURNAMENT", "The guild plays in tournament " + other
                + ": it can't check in to another one");
    }

    /**
     * Each run of a tournament (D190): its guilds stay busy at least {@link #KEEP_BUSY} ahead, also when it runs later than its plan.
     * Writes about every 10 minutes; the rows in the order of the tournament's key, so by guild id. @return how many
     */
    public int keepInTournament(long contestId, Instant now) {
        return guilds.keepInTournament(contestId, now.plus(KEEP_BUSY).plus(KEEP_STEP), now.plus(KEEP_BUSY));
    }

    /** The guild is out of the tournament, or withdrew: it may queue and challenge again. */
    public void leaveTournament(long guildId, long contestId) {
        guilds.leaveTournament(guildId, contestId);
    }

    /** The end or the cancel of a tournament: every guild in it is free again. @return how many */
    public int endTournament(long contestId) {
        return guilds.endTournament(contestId);
    }

    /** A game of a tournament (D186), as the contest module sees it. */
    @Value
    public static class ContestGameState {
        long guildMatchId;
        long contestId;
        int round;
        int slot;
        int gameNo;
        /** CREATED or RESERVED: it starts or plays. */
        boolean open;
        /** CREATED: stored, its room isn't open yet. */
        boolean starting;
        Instant createdAt;
        /** Ended with a result: FINISHED (else VOID, or still open). */
        boolean finished;
        /** It ended before any starter got a ticket (NO_ROOM, START_FAILED; TIMEOUT before its room opened): it may start again. */
        boolean notStarted;
        /** GOAL, TIME, FORFEIT; VOID, DRAIN, NO_ROOM, START_FAILED, TIMEOUT, ADMIN; null while open. */
        String endReason;
        /** Finished: the guild of the side that won; null for a draw, and while it isn't finished. */
        Long winnerGuildId;
    }

    /** The last game of a slot of a tournament's bracket (the newest), if one was made. */
    public Optional<ContestGameState> lastGame(long contestId, int round, int slot) {
        return matches.findByContestIdAndBracketRoundAndBracketSlotOrderByIdDesc(contestId, round, slot, PageRequest.of(0, 1)).stream()
                .findFirst().map(this::gameState);
    }

    /** The guild match, if it is a game of a tournament. */
    public Optional<ContestGameState> contestGame(long guildMatchId) {
        return matches.findById(guildMatchId).filter(m -> m.getContestId() != null).map(this::gameState);
    }

    /** The guild's starters who played a game of the tournament to its result (the box of its prize). */
    public List<Long> contestPlayers(long contestId, long guildId) {
        return matches.contestPlayersOf(contestId, guildId).stream().map(Number::longValue).collect(Collectors.toList());
    }

    private ContestGameState gameState(GuildMatch m) {
        boolean finished = m.getStatus() == GuildMatchStatus.FINISHED;
        Long winner = null;
        if (finished) {
            List<GuildMatchSide> list = sides.findByGuildMatchIdOrderByTeam(m.getId());
            List<GuildMatchSide> first = list.stream().filter(s -> Integer.valueOf(1).equals(s.getPlace())).collect(Collectors.toList());
            winner = first.size() == 1 ? first.get(0).getGuildId() : null; // both 1st: a draw
        }
        boolean notStarted = GuildMatch.NO_ROOM.equals(m.getEndReason()) || GuildMatch.START_FAILED.equals(m.getEndReason())
                || GuildMatch.TIMEOUT.equals(m.getEndReason()) && m.getRoomId() == null; // the lobby stopped in its start
        return new ContestGameState(m.getId(), m.getContestId(), m.getBracketRound(), m.getBracketSlot(), m.getGameNo(),
                m.getStatus().isOpen(), m.getStatus() == GuildMatchStatus.CREATED, m.getCreatedAt(), finished, notStarted,
                m.getEndReason(), winner);
    }

    /**
     * A tournament game that the lobby stored before its restart and that has no room yet: the start that made it is gone, so it
     * is VOID (START_FAILED) now, not at its timeout. In the caller's transaction, after the tournament's lock.
     *
     * @return false if it isn't CREATED any more
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean voidLostStart(long guildMatchId, Instant now) {
        return matches.voidIfCreated(guildMatchId, GuildMatch.START_FAILED, now) == 1;
    }

    /** The guild of a player, if it is in one. */
    public Optional<Long> guildOf(long accountId) {
        return members.guildIdOf(accountId);
    }

    /** The members of a guild (none for a guild that is gone). */
    public List<Long> members(long guildId) {
        return members.findByGuildIdOrderByJoinedAtAscAccountIdAsc(guildId).stream().map(GuildMember::getAccountId)
                .collect(Collectors.toList());
    }

    /** The badges of these guilds; one that isn't found any more is "?". */
    public Map<Long, GuildBadge> badges(Collection<Long> guildIds) {
        Map<Long, Guild> found = guilds.findAllById(guildIds).stream().collect(Collectors.toMap(Guild::getId, Function.identity()));
        Map<Long, GuildBadge> out = new HashMap<>();
        for (Long id : guildIds) {
            Guild g = found.get(id);
            out.put(id, g == null ? GuildBadge.unknown(id) : GuildBadge.of(g));
        }
        return out;
    }

    private static SeasonRow row(GuildPoints p) {
        return new SeasonRow(p.getGuildId(), p.getRating(), p.getRankedWars());
    }
}
