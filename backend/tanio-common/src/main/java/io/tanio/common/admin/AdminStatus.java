package io.tanio.common.admin;

import io.tanio.common.events.Outbox;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;

/** Collects the status page from the tables "job_lock" and "outbox". */
public class AdminStatus {

    private final String service;
    private final String version;
    private final JdbcTemplate jdbc;
    private final Outbox outbox;
    private final Clock clock;
    private final Instant startedAt;

    public AdminStatus(String service, String version, JdbcTemplate jdbc, Outbox outbox, Clock clock) {
        this.service = service;
        this.version = version;
        this.jdbc = jdbc;
        this.outbox = outbox;
        this.clock = clock;
        this.startedAt = clock.instant();
    }

    public ServiceStatus read() {
        List<ServiceStatus.Job> jobs = jdbc.query("SELECT name, last_run_at, last_result FROM job_lock ORDER BY name", (rs, i) -> {
            Timestamp lastRun = rs.getTimestamp(2);
            return new ServiceStatus.Job(rs.getString(1), lastRun == null ? null : lastRun.toInstant(), rs.getString(3));
        });
        return new ServiceStatus(service, version, startedAt, clock.instant(), jobs, outbox.undelivered());
    }
}
