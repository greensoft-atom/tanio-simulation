package io.tanio.common.data;

import java.lang.management.ManagementFactory;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Runs a timed job on one instance only, although every instance of the service starts it (table "job_lock").
 * The last result is shown by GET /api/v1/admin/(service)/status.
 */
@Slf4j
@RequiredArgsConstructor
public class JobRunner {

    /** Process id and computer, for example 4711@app1. */
    private static final String OWNER = shorten(ManagementFactory.getRuntimeMXBean().getName(), 60);

    private final JdbcTemplate jdbc;
    private final Clock clock;

    /**
     * @param maxTime if the process dies during the job, another instance may take the job after this time
     * @param job     does the work and returns a short result, for example "3 bans ended"
     */
    public void run(String name, Duration maxTime, Supplier<String> job) {
        if (!lock(name, maxTime)) {
            return; // another instance is just doing it
        }
        String result;
        try {
            result = job.get();
        } catch (RuntimeException e) {
            log.error("Job {} failed", name, e);
            result = "FAILED: " + e;
        }
        Timestamp now = Timestamp.from(clock.instant());
        jdbc.update("UPDATE job_lock SET locked_until = ?, last_run_at = ?, last_result = ? WHERE name = ? AND owner = ?",
                now, now, shorten(result, 255), name, OWNER);
    }

    private boolean lock(String name, Duration maxTime) {
        Timestamp now = Timestamp.from(clock.instant());
        jdbc.update("INSERT IGNORE INTO job_lock (name, locked_until) VALUES (?, ?)", name, now);
        return jdbc.update("UPDATE job_lock SET owner = ?, locked_until = ? WHERE name = ? AND locked_until <= ?",
                OWNER, Timestamp.from(clock.instant().plus(maxTime)), name, now) == 1;
    }

    private static String shorten(String text, int length) {
        return text.length() <= length ? text : text.substring(0, length);
    }
}
