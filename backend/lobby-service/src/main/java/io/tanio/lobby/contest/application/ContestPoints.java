package io.tanio.lobby.contest.application;

import io.tanio.common.data.Json;
import io.tanio.common.events.ResultRecorded;
import io.tanio.lobby.contest.domain.ContestEntryRepository;
import io.tanio.lobby.contest.domain.ContestMemberScoreRepository;
import io.tanio.lobby.contest.domain.ContestRepository;
import io.tanio.lobby.contest.domain.ContestStatus;
import io.tanio.lobby.contest.domain.PointsRules;
import io.tanio.lobby.guild.application.GuildSettings;
import io.tanio.lobby.guild.application.GuildsForContests;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The points of points events (guild-battles.md §5.2, D185), from the lives of guild members (ResultRecorded). A life counts for each
 * running points event whose modes have its mode and whose window has its end, if it wasn't friendly and the player has been a
 * member of the ticket's guild for guild.treasury-member-hours and still is one, in a guild of the event's level. The guild's row is
 * locked (as for the guild exp), so its points are written again from its best members without a race.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ContestPoints {

    /** The running points events are read again after this time; publish and cancel take effect within it. */
    static final Duration FRESH = Duration.ofSeconds(10);

    private final ContestRepository contests;
    private final ContestEntryRepository entries;
    private final ContestMemberScoreRepository scores;
    private final GuildsForContests guilds;
    private final GuildSettings guildSettings;
    private final Json json;
    private final Clock clock;
    private volatile Running running = new Running(Instant.EPOCH, null);

    /** A running points event, as the counting needs it. */
    @Value
    private static class Counting {
        long contestId;
        Instant startsAt;
        Instant endsAt;
        int minGuildLevel;
        PointsRules rules;
    }

    @Value
    private static class Running {
        Instant readAt;
        List<Counting> events;
    }

    /** Part of the transaction of the event inbox, so a life counts once. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void result(long accountId, ResultRecorded result) {
        Long guildId = result.getGuildId();
        Instant endedAt = result.getEndedAt();
        if (guildId == null || endedAt == null || Boolean.TRUE.equals(result.getFriendly())) {
            return;
        }
        for (Counting c : running()) {
            if (!c.getRules().counts(result.getMode()) || endedAt.isBefore(c.getStartsAt()) || !endedAt.isBefore(c.getEndsAt())) {
                continue;
            }
            long points = c.getRules().pointsOf(result.getKills(), result.qualifiedWin(), result.getScore());
            if (points > 0) {
                count(c, accountId, guildId, points, endedAt);
            }
        }
    }

    private void count(Counting c, long accountId, long guildId, long points, Instant endedAt) {
        Instant joinedBy = endedAt.minus(guildSettings.treasuryMemberTime());
        if (!guilds.lockForPoints(guildId, accountId, joinedBy, c.getMinGuildLevel())) {
            return; // not a member long enough, not any more, or a guild below the level or gone
        }
        if (!ContestStatus.RUNNING.name().equals(contests.statusForShare(c.getContestId()))) {
            return; // closed or cancelled since the list was read; the shared lock waits for a close that runs now
        }
        entries.open(c.getContestId(), guildId, clock.instant());
        scores.add(c.getContestId(), accountId, guildId, points);
        entries.setPoints(c.getContestId(), guildId, scores.topSum(c.getContestId(), guildId, c.getRules().getTopMembers()));
    }

    /** The running points events, read again after {@link #FRESH}. */
    private List<Counting> running() {
        Instant now = clock.instant();
        Running cached = running;
        if (cached.getEvents() != null && now.isBefore(cached.getReadAt().plus(FRESH))) {
            return cached.getEvents();
        }
        List<Counting> events = new ArrayList<>();
        for (ContestRepository.RunningPoints c : contests.runningPoints()) {
            try {
                events.add(new Counting(c.getId(), c.getStartsAt(), c.getEndsAt(), c.getMinGuildLevel(),
                        PointsRules.read(json.tree(c.getRules()))));
            } catch (IllegalArgumentException e) {
                // saved rules are checked; a row changed by hand must not stop the guild exp of every life
                log.error("Contest {}: its rules can't be read, no life counts for it: {}", c.getId(), e.getMessage());
            }
        }
        running = new Running(now, events);
        return events;
    }
}
