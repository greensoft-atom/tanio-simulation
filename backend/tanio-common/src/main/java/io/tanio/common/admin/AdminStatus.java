package io.tanio.common.admin;

import java.sql.ResultSet;
import java.sql.SQLException;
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
    private final Clock clock;
    private final Instant startedAt;

    public AdminStatus(String service, String version, JdbcTemplate jdbc, Clock clock) {
        this.service = service;
        this.version = version;
        this.jdbc = jdbc;
        this.clock = clock;
        this.startedAt = clock.instant();
    }

    public ServiceStatus read() {
        List<ServiceStatus.Job> jobs = jdbc.query("SELECT name, last_run_at, last_result FROM job_lock ORDER BY name",
                (rs, i) -> new ServiceStatus.Job(rs.getString(1), instant(rs, 2), rs.getString(3)));
        // All receivers are listed, because the index starts with the receiver. Without it MySQL would read the whole table.
        List<ServiceStatus.Events> events = jdbc.query(
                "SELECT destination, SUM(status IN ('PENDING', 'WAITING')), SUM(status = 'DEAD'), MIN(created_at)"
                + " FROM outbox WHERE destination IN ('identity', 'player', 'ranking', 'lobby') AND status IN ('PENDING', 'WAITING', 'DEAD')"
                + " GROUP BY destination ORDER BY destination",
                (rs, i) -> new ServiceStatus.Events(rs.getString(1), rs.getLong(2), rs.getLong(3), instant(rs, 4)));
        return new ServiceStatus(service, version, startedAt, clock.instant(), jobs, events);
    }

    private static Instant instant(ResultSet rs, int column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
