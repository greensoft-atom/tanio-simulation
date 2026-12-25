package io.tanio.common.data;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;

/** Deletes old rows every night (docs/backend/database.md, section 7). */
@Slf4j
@RequiredArgsConstructor
public class PurgeJob {

    private final PurgeRules rules;
    private final JdbcTemplate jdbc;
    private final JobRunner jobs;
    private final Clock clock;

    @Scheduled(cron = "0 0 4 * * *", zone = "UTC")
    public void run() {
        jobs.run("purge", Duration.ofHours(2), this::purgeAll);
    }

    /** A mistake in one rule doesn't stop the others. */
    String purgeAll() {
        List<String> deleted = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        rules.getRules().forEach((name, rule) -> {
            try {
                deleted.add(name + " " + purge(rule));
            } catch (RuntimeException e) {
                log.error("Purge of {} failed", name, e);
                failed.add(name);
            }
        });
        return (failed.isEmpty() ? "" : "FAILED: " + failed + ". ") + "Deleted rows: " + String.join(", ", deleted);
    }

    /** A commit after every step of {@code rows} rows (1,000 unless the rule says less), so the job never blocks the game for long. */
    private long purge(PurgeRules.Rule rule) {
        int rows = rule.getRows();
        if (rows < 1) {
            throw new IllegalStateException("rows must be 1 or more: " + rows);
        }
        String sql = "DELETE FROM " + rule.getTable() + " WHERE " + rule.getTime() + " < ?"
                + (rule.isDayText() ? " AND " + rule.getTime() + " >= '0'" : "") // the same range of the index
                + (rule.getOnly() == null ? "" : " AND (" + rule.getOnly() + ")") + " LIMIT " + rows;
        Instant cut = clock.instant().minus(Duration.ofDays(rule.getDays()));
        Object oldest = rule.isDayText() ? LocalDateTime.ofInstant(cut, ZoneOffset.UTC).toLocalDate().toString() : Timestamp.from(cut);
        long sum = 0;
        int step;
        do {
            step = jdbc.update(sql, oldest);
            sum += step;
        } while (step == rows);
        return sum;
    }
}
