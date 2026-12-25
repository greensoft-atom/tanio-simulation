package io.tanio.lobby.guild.application;

import io.tanio.common.data.GameDay;
import io.tanio.common.data.JobRunner;
import io.tanio.common.data.Transactions;
import io.tanio.lobby.guild.domain.GuildMatchPlayerRepository;
import io.tanio.lobby.guild.domain.GuildMatchRepository;
import io.tanio.lobby.guild.domain.GuildMatchSideRepository;
import io.tanio.lobby.guild.domain.GuildPointsRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The guild rows that the purge job of tanio-common can't delete (database.md §7, D192), every night at 03:40 UTC: weekly guild
 * points older than 13 weeks (they have a week key, no time), and ended guild matches outside contests 400 days after they were made,
 * with their players and sides (they go in three tables). The matches of contests stay as long as the contests: for ever.
 * Small steps, each with its own commit; the last result is on the status page (job guild-purge).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GuildPurge {

    static final String NAME = "guild-purge";
    static final int KEEP_WEEKS = 13;
    /** As long as the treasury ledger that names them (13 months). */
    static final Duration KEEP_MATCHES = Duration.ofDays(400);
    static final int WEEK_ROWS = 1_000;
    /** Matches per step: with up to 20 starters each, at most 1,000 rows per statement and one commit for the step. */
    static final int MATCHES = 50;
    /** 100,000 matches a night at most, so a step that finds rows it can't delete never runs for ever. */
    static final int MAX_STEPS = 2_000;

    private final GuildPointsRepository points;
    private final GuildMatchRepository matches;
    private final GuildMatchSideRepository sides;
    private final GuildMatchPlayerRepository players;
    private final GameDay gameDay;
    private final Transactions transactions;
    private final JobRunner jobs;
    private final Clock clock;

    @Scheduled(cron = "0 40 3 * * *", zone = "UTC")
    void run() {
        jobs.run(NAME, Duration.ofMinutes(30), this::purge);
    }

    /** A failure of one part doesn't stop the other; the result goes to the status page. */
    public String purge() {
        Instant now = clock.instant();
        List<String> done = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        part("weekly guild points", () -> weeks(now) + " weekly guild points", done, failed);
        part("guild matches", () -> matches(now), done, failed);
        return (failed.isEmpty() ? "" : "FAILED: " + failed + ". ") + "Deleted: " + String.join(", ", done);
    }

    private static void part(String name, Supplier<String> work, List<String> done, List<String> failed) {
        try {
            done.add(work.get());
        } catch (RuntimeException e) {
            log.error("Guild purge of the {} failed, the next night tries again", name, e);
            failed.add(name);
        }
    }

    private long weeks(Instant now) {
        String oldest = GameDay.weekKey(gameDay.of(now).minusWeeks(KEEP_WEEKS));
        long sum = 0;
        int step;
        do {
            step = transactions.run(() -> points.purgeWeeks(oldest, WEEK_ROWS));
            sum += step;
        } while (step == WEEK_ROWS);
        return sum;
    }

    private String matches(Instant now) {
        Instant cut = now.minus(KEEP_MATCHES);
        long sum = 0;
        int steps = 0;
        int[] step;
        do {
            step = transactions.run(() -> matchStep(cut));
            sum += step[1];
            steps++;
        } while (step[0] == MATCHES && steps < MAX_STEPS);
        return sum + " guild matches (steps: " + steps + ")";
    }

    /**
     * The oldest ended matches go with their players and sides; open ones stay (the timeout ends them). Their rows are locked first,
     * in id order, as every change of a guild match begins.
     *
     * @return the matches found, and those deleted
     */
    private int[] matchStep(Instant cut) {
        List<Long> found = matches.endedBefore(cut, MATCHES).stream().map(Number::longValue).collect(Collectors.toList());
        if (found.isEmpty()) {
            return new int[] {0, 0};
        }
        List<Long> old = matches.lockEnded(found).stream().map(Number::longValue).collect(Collectors.toList());
        if (!old.isEmpty()) {
            players.deleteOfMatches(old);
            sides.deleteOfMatches(old);
            matches.deleteByIds(old);
        }
        return new int[] {found.size(), old.size()};
    }
}
