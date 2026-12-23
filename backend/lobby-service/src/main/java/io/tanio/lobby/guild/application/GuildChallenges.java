package io.tanio.lobby.guild.application;

import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.game.data.GameData;
import io.tanio.game.data.Mode;
import io.tanio.game.data.RuleSet;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildChallenge;
import io.tanio.lobby.guild.domain.GuildChallengeRepository;
import io.tanio.lobby.guild.domain.GuildChallengeStatus;
import io.tanio.lobby.guild.domain.GuildMember;
import io.tanio.lobby.guild.domain.StatPolicy;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Guild challenges (guild-battles.md §4, D165(3), D175, D183): a leader or vice challenges another guild to a friendly match of 5 v 5
 * or 10 v 10, with a rule set (KILLS or DOMINATION) and a stat policy (NORMAL or EQUAL). One for now is open 10 minutes; the other
 * guild's opener starts it with a ready squad over the lobby socket (squad.accept), or a leader or vice declines it. One at a time
 * (startsAt) is agreed first, and started from 5 minutes before its time to 10 minutes after it; until its time either guild may
 * call it off. At most 5 pending (OPEN or AGREED) per guild, one to the same guild. Friendly: only match history.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GuildChallenges {

    static final String NOTICE = "GUILD_CHALLENGE";
    static final String DECLINED_NOTICE = "GUILD_CHALLENGE_DECLINED";
    static final String AGREED_NOTICE = "GUILD_CHALLENGE_AGREED";
    static final String CANCELLED_NOTICE = "GUILD_CHALLENGE_CANCELLED";
    static final String SOON_NOTICE = "GUILD_CHALLENGE_SOON";
    private static final List<GuildChallengeStatus> PENDING = Arrays.asList(GuildChallengeStatus.OPEN, GuildChallengeStatus.AGREED);

    private final Guilds guilds;
    private final GuildChallengeRepository challenges;
    private final GameData gameData;
    private final Transactions transactions;

    /**
     * @param ruleSet    KILLS (null) or DOMINATION
     * @param statPolicy NORMAL (null) or EQUAL
     * @param startsAt   null for now, else on a full minute 15 minutes to 7 days ahead
     */
    public ChallengeInfo create(long me, long toGuildId, int playersPerSide, String ruleSet, String statPolicy, Instant startsAt) {
        if (playersPerSide != GuildWarSettings.RANKED_SIZE && playersPerSide != GuildWarSettings.MAX_SIZE) {
            throw invalid("playersPerSide: 5 or 10");
        }
        RuleSet rules = ruleSet(ruleSet);
        if (rules == RuleSet.DOMINATION && gameData.mode(Mode.GUILD_WAR).getDomination() == null) {
            throw invalid("ruleSet: DOMINATION isn't in the game data of " + Mode.GUILD_WAR);
        }
        StatPolicy stats = statPolicy(statPolicy);
        return transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeads(mine.getMember());
            long from = mine.getGuild().getId();
            Instant now = guilds.now();
            Instant expiresAt = startsAt == null ? now.plus(GuildWarSettings.CHALLENGE_LIFETIME) : answerBy(startsAt, now);
            Guild to = guilds.guilds.findById(toGuildId).filter(Guild::isActive).orElseThrow(Guilds::guildNotFound);
            if (to.getId() == from) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_CHALLENGE_SELF", "A guild can't challenge itself");
            }
            Guilds.checkNotInTournament(mine.getGuild(), now);
            Guilds.checkNotInTournament(to, now);
            if (challenges.isPending(from, to.getId(), now)) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_CHALLENGE_OPEN", "There's an open or agreed challenge to this guild"
                        + " already");
            }
            if (challenges.pendingFrom(from, now) >= GuildWarSettings.MAX_OPEN_CHALLENGES) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_CHALLENGE_LIMIT", "A guild has at most "
                        + GuildWarSettings.MAX_OPEN_CHALLENGES + " open or agreed challenges");
            }
            if (challenges.countByFromGuildIdAndCreatedAtAfter(from, now.minus(Duration.ofHours(1)))
                    >= GuildWarSettings.MAX_CHALLENGES_PER_HOUR) { // each one notifies the other guild's leaders
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_CHALLENGE_LIMIT", "A guild sends at most "
                        + GuildWarSettings.MAX_CHALLENGES_PER_HOUR + " challenges an hour");
            }
            GuildChallenge c = challenges.saveAndFlush(GuildChallenge.open(from, to.getId(), playersPerSide, rules, stats, startsAt, me,
                    now, expiresAt));
            ChallengeInfo info = ChallengeInfo.of(c, GuildBadge.of(mine.getGuild()), GuildBadge.of(to));
            guilds.notify(leadersOf(to.getId()), NOTICE, info);
            return info;
        });
    }

    /** The pending (OPEN or AGREED) challenges that my guild sent or got, oldest first. Every member sees them. */
    public List<ChallengeInfo> mine(long me) {
        return transactions.run(() -> {
            long guildId = guilds.members.guildIdOf(me).orElseThrow(Guilds::none);
            return infos(challenges.pendingOf(guildId, guilds.now()));
        });
    }

    /** The challenged guild agrees to a challenge at a time: AGREED; the leaders of who challenged get GUILD_CHALLENGE_AGREED. */
    public ChallengeInfo agree(long me, long challengeId) {
        return transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeads(mine.getMember());
            GuildChallenge c = openOne(challengeId);
            if (c.getToGuildId() != mine.getGuild().getId()) {
                throw gone();
            }
            Guilds.checkNotInTournament(mine.getGuild(), guilds.now());
            Guild from = guilds.guilds.findById(c.getFromGuildId()).orElseThrow(Guilds::guildNotFound); // not locked: only read
            Guilds.checkNotInTournament(from, guilds.now());
            if (!c.isScheduled()) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_CHALLENGE_NOW", "This challenge is for now: start it with a ready"
                        + " squad");
            }
            c.agreed();
            ChallengeInfo info = info(c);
            guilds.notify(leadersOf(c.getFromGuildId()), AGREED_NOTICE, info);
            return info;
        });
    }

    /** The challenged guild says no to an open challenge: DECLINED; who challenged gets notify GUILD_CHALLENGE_DECLINED. */
    public ChallengeInfo decline(long me, long challengeId) {
        return transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeads(mine.getMember());
            GuildChallenge c = openOne(challengeId);
            if (c.getToGuildId() != mine.getGuild().getId()) {
                throw gone();
            }
            c.ended(GuildChallengeStatus.DECLINED);
            ChallengeInfo info = info(c);
            guilds.notify(c.getCreatedBy(), DECLINED_NOTICE, info);
            return info;
        });
    }

    /**
     * CANCELLED: who challenged takes back an open challenge, or either guild calls off an agreed one before its time. The other
     * guild's leaders and vices get notify GUILD_CHALLENGE_CANCELLED; after the reminder every member of both guilds gets it.
     */
    public ChallengeInfo cancel(long me, long challengeId) {
        return transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeads(mine.getMember());
            long guildId = mine.getGuild().getId();
            Instant now = guilds.now();
            GuildChallenge c = challenges.lockById(challengeId).orElseThrow(GuildChallenges::gone);
            boolean agreed = c.isAgreedAndAhead(now);
            boolean mayCancel = c.getFromGuildId() == guildId ? c.isOpen(now) || agreed : c.getToGuildId() == guildId && agreed;
            if (!mayCancel) {
                throw gone();
            }
            return cancelled(c, c.getFromGuildId() == guildId ? c.getToGuildId() : c.getFromGuildId());
        });
    }

    /**
     * A guild is disbanded, under its lock: its pending challenges are CANCELLED, and the other guilds hear of it, so none of them
     * waits for a guild that is gone or counts it for its limits.
     */
    void guildGone(long guildId) {
        transactions.run(() -> {
            for (GuildChallenge pending : challenges.pendingOf(guildId, guilds.now())) {
                challenges.lockById(pending.getId()).filter(c -> c.isPending(guilds.now())).ifPresent(c -> cancelled(c,
                        c.getFromGuildId() == guildId ? c.getToGuildId() : c.getFromGuildId()));
            }
        });
    }

    private ChallengeInfo cancelled(GuildChallenge c, long otherGuildId) {
        c.ended(GuildChallengeStatus.CANCELLED);
        ChallengeInfo info = info(c);
        List<Long> to = c.getRemindedAt() == null ? leadersOf(otherGuildId) : membersOfBoth(c);
        guilds.notify(to, CANCELLED_NOTICE, info);
        return info;
    }

    /**
     * For squad.accept: a challenge to this guild that may be started now, read without a lock (GuildMatches.create checks it again,
     * locked).
     *
     * @throws ApiException GUILD_CHALLENGE_GONE, GUILD_CHALLENGE_NOT_YET (at a time: not agreed yet, or before its window)
     */
    public ChallengeInfo playableTo(long challengeId, long guildId) {
        return transactions.run(() -> {
            Instant now = guilds.now();
            GuildChallenge c = challenges.findById(challengeId).filter(x -> x.getToGuildId() == guildId && x.isPending(now))
                    .orElseThrow(GuildChallenges::gone);
            if (!c.isPlayable(now)) {
                throw notYet(c);
            }
            return info(c);
        });
    }

    /** For the admin: the 50 newest challenges that the guild sent or got. */
    public List<ChallengeInfo> ofGuild(long guildId) {
        return transactions.run(() -> infos(challenges.ofGuild(guildId, PageRequest.of(0, 50))));
    }

    /**
     * Every minute: the pending challenges that ran out are EXPIRED, and the agreed ones whose time is near remind both guilds. A row
     * that fails waits for the next minute without holding up the others.
     */
    @Scheduled(fixedDelay = 60_000, initialDelay = 45_000)
    void everyMinute() {
        try {
            expire();
        } catch (RuntimeException e) {
            log.warn("Guild challenges: the expiry failed, the next minute tries again: {}", e.toString());
        }
        try {
            remind();
        } catch (RuntimeException e) {
            log.warn("Guild challenges: the reminders failed, the next minute tries again: {}", e.toString());
        }
    }

    /** @return the challenges that ran out now: EXPIRED */
    public int expire() {
        Instant now = guilds.now();
        List<GuildChallenge> late = transactions.run(() -> challenges.findByStatusInAndExpiresAtBeforeOrderById(PENDING, now,
                PageRequest.of(0, 500)));
        int expired = 0;
        for (GuildChallenge c : late) {
            try {
                expired += transactions.run(() -> challenges.lockById(c.getId())
                        .filter(x -> PENDING.contains(x.getStatus()) && !x.isPending(now)).map(x -> {
                            x.ended(GuildChallengeStatus.EXPIRED);
                            return 1;
                        }).orElse(0));
            } catch (RuntimeException e) {
                log.warn("Guild challenge {}: not expired now, the next minute tries again: {}", c.getId(), e.toString());
            }
        }
        return expired;
    }

    /**
     * Once per agreed challenge, 5 minutes before its time: every member of both guilds gets notify GUILD_CHALLENGE_SOON, so the
     * squads form (D183).
     *
     * @return the challenges whose guilds were reminded now
     */
    public int remind() {
        Instant now = guilds.now();
        List<GuildChallenge> near = transactions.run(() -> challenges.findByStatusAndRemindedAtIsNullAndStartsAtLessThanEqualOrderById(
                GuildChallengeStatus.AGREED, now.plus(GuildChallenge.PLAY_BEFORE), PageRequest.of(0, 500)));
        int reminded = 0;
        for (GuildChallenge c : near) {
            try {
                reminded += transactions.run(() -> challenges.lockById(c.getId())
                        .filter(x -> x.getRemindedAt() == null && x.isPlayable(now)).map(x -> {
                            x.reminded(now);
                            guilds.notify(membersOfBoth(x), SOON_NOTICE, info(x));
                            return 1;
                        }).orElse(0));
            } catch (RuntimeException e) {
                log.warn("Guild challenge {}: no reminder now, the next minute tries again: {}", c.getId(), e.toString());
            }
        }
        return reminded;
    }

    private static RuleSet ruleSet(String name) {
        if (name == null) {
            return RuleSet.KILLS;
        }
        try {
            RuleSet rules = RuleSet.valueOf(name);
            if (rules.fits(Mode.GUILD_WAR)) {
                return rules;
            }
        } catch (IllegalArgumentException e) {
            // the message below
        }
        throw invalid("ruleSet: KILLS or DOMINATION");
    }

    private static StatPolicy statPolicy(String name) {
        if (name == null) {
            return StatPolicy.NORMAL;
        }
        try {
            return StatPolicy.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw invalid("statPolicy: NORMAL or EQUAL");
        }
    }

    /**
     * A challenge at a time is on a full minute, from the minute of now + 15 min (a client may round it) to 7 days ahead; it is
     * answered within 24 hours, and before its time.
     */
    private static Instant answerBy(Instant startsAt, Instant now) {
        Instant earliest = now.plus(GuildWarSettings.SCHEDULE_FROM).truncatedTo(ChronoUnit.MINUTES);
        if (!startsAt.truncatedTo(ChronoUnit.MINUTES).equals(startsAt) || startsAt.isBefore(earliest)
                || startsAt.isAfter(now.plus(GuildWarSettings.SCHEDULE_UNTIL))) {
            throw invalid("startsAt: on a full minute, " + GuildWarSettings.SCHEDULE_FROM.toMinutes() + " minutes to "
                    + GuildWarSettings.SCHEDULE_UNTIL.toDays() + " days ahead");
        }
        Instant latest = now.plus(GuildWarSettings.AGREE_WITHIN);
        return startsAt.isBefore(latest) ? startsAt : latest;
    }

    private GuildChallenge openOne(long challengeId) {
        GuildChallenge c = challenges.lockById(challengeId).orElseThrow(GuildChallenges::gone);
        if (!c.isOpen(guilds.now())) {
            throw gone();
        }
        return c;
    }

    private List<Long> leadersOf(long guildId) {
        return guilds.members.findByGuildIdOrderByJoinedAtAscAccountIdAsc(guildId).stream().filter(m -> m.getRole().leads())
                .map(GuildMember::getAccountId).collect(Collectors.toList());
    }

    private List<Long> membersOfBoth(GuildChallenge c) {
        return Stream.of(c.getFromGuildId(), c.getToGuildId()).flatMap(g -> guilds.members.findByGuildIdOrderByJoinedAtAscAccountIdAsc(g)
                .stream()).map(GuildMember::getAccountId).collect(Collectors.toList());
    }

    private ChallengeInfo info(GuildChallenge c) {
        return infos(Collections.singletonList(c)).get(0);
    }

    private List<ChallengeInfo> infos(Collection<GuildChallenge> list) {
        Set<Long> ids = new HashSet<>();
        for (GuildChallenge c : list) {
            ids.add(c.getFromGuildId());
            ids.add(c.getToGuildId());
        }
        Map<Long, Guild> found = guilds.guilds.findAllById(ids).stream().collect(Collectors.toMap(Guild::getId, Function.identity()));
        List<ChallengeInfo> result = new ArrayList<>();
        for (GuildChallenge c : list) {
            result.add(ChallengeInfo.of(c, badge(found, c.getFromGuildId()), badge(found, c.getToGuildId())));
        }
        return result;
    }

    static GuildBadge badge(Map<Long, Guild> found, long guildId) {
        Guild g = found.get(guildId);
        return g == null ? GuildBadge.unknown(guildId) : GuildBadge.of(g);
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
    }

    static ApiException gone() {
        return new ApiException(HttpStatus.CONFLICT, "GUILD_CHALLENGE_GONE", "The challenge isn't open any more");
    }

    private static ApiException notYet(GuildChallenge c) {
        String agreeFirst = c.getStatus() == GuildChallengeStatus.OPEN ? "agree to its time first; " : "";
        return new ApiException(HttpStatus.CONFLICT, "GUILD_CHALLENGE_NOT_YET", "The challenge starts at " + c.getStartsAt() + ": "
                + agreeFirst + "it can be started from " + GuildChallenge.PLAY_BEFORE.toMinutes() + " minutes before");
    }
}
