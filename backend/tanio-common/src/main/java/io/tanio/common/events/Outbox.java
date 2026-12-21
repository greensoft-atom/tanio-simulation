package io.tanio.common.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.data.TimeUuid;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Events for other services (table "outbox"). They're written in the same transaction as the change itself and sent
 * afterwards by {@link OutboxRelay}. So an event is never lost, and there's never an event without the change.
 */
@RequiredArgsConstructor
public class Outbox {

    static final int MAX_ATTEMPTS = 20;
    private static final long LONGEST_WAIT_SECONDS = 300;

    private final EventSettings settings;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final Clock clock;

    /**
     * Lock the row of the account or guild before: then its events have the right order.
     *
     * @param data one of the event classes in this package, for example AccountStatusChanged
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(Long aggregateId, Object data, String... receivers) {
        Instant now = clock.instant();
        byte[] eventId = TimeUuid.toBytes(TimeUuid.create(now));
        for (String receiver : receivers) {
            if (!settings.getReceivers().containsKey(receiver)) {
                throw new IllegalStateException("tanio.events.receivers has no address for " + receiver);
            }
            jdbc.update("INSERT INTO outbox (event_id, destination, type, aggregate_id, payload, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                    eventId, receiver, data.getClass().getSimpleName(), aggregateId, toJson(data), Timestamp.from(now));
        }
    }

    /**
     * The next events for a receiver, oldest first. If an event was refused, the later ones of the same account or guild
     * aren't in the list until it's their turn.
     */
    List<OutboxEntry> next(String receiver, int limit) {
        jdbc.update("UPDATE outbox SET status = 'PENDING' WHERE destination = ? AND status = 'WAITING' AND next_attempt_at <= ?",
                receiver, Timestamp.from(clock.instant()));
        // Two queries on purpose. In one query with NOT EXISTS, MySQL reads the whole table instead of the index.
        String blocked = String.join(",", jdbc.queryForList(
                "SELECT DISTINCT aggregate_id FROM outbox WHERE destination = ? AND status = 'WAITING'", String.class, receiver));
        return jdbc.query("SELECT * FROM outbox WHERE destination = ? AND status = 'PENDING'"
                + (blocked.isEmpty() ? "" : " AND aggregate_id NOT IN (" + blocked + ")") + " ORDER BY id LIMIT ?",
                (rs, i) -> read(rs), receiver, limit);
    }

    void sent(List<OutboxEntry> entries) {
        if (!entries.isEmpty()) {
            String ids = entries.stream().map(e -> e.getId().toString()).collect(Collectors.joining(","));
            jdbc.update("UPDATE outbox SET status = 'SENT', sent_at = ? WHERE id IN (" + ids + ")", Timestamp.from(clock.instant()));
        }
    }

    /** The waiting time doubles: 2 s, 4 s, 8 s … at most 5 min. After 20 refusals (about 70 min) the event is DEAD. */
    OutboxEntry.Status refused(OutboxEntry entry, String reason) {
        int attempts = entry.getAttempts() + 1;
        OutboxEntry.Status status = attempts >= MAX_ATTEMPTS ? OutboxEntry.Status.DEAD : OutboxEntry.Status.WAITING;
        Duration wait = Duration.ofSeconds(Math.min(LONGEST_WAIT_SECONDS, 1L << attempts));
        jdbc.update("UPDATE outbox SET status = ?, attempts = ?, next_attempt_at = ?, last_error = ? WHERE id = ?",
                status.name(), attempts, Timestamp.from(clock.instant().plus(wait)),
                reason.length() <= 255 ? reason : reason.substring(0, 255), entry.getId());
        return status;
    }

    /** The newest rows with this status, for the admin page. */
    public List<OutboxEntry> find(OutboxEntry.Status status, Long beforeId, int limit) {
        return jdbc.query("SELECT * FROM outbox WHERE destination IN ('identity', 'player', 'ranking', 'lobby') AND status = ? AND id < ?"
                + " ORDER BY id DESC LIMIT ?", (rs, i) -> read(rs), status.name(), beforeId == null ? Long.MAX_VALUE : beforeId, limit);
    }

    /** Only a DEAD event. Empty = there's none with this id. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<OutboxEntry> sendAgain(Long id) {
        if (jdbc.update("UPDATE outbox SET status = 'PENDING', attempts = 0, next_attempt_at = NULL WHERE id = ? AND status = 'DEAD'", id) == 0) {
            return Optional.empty();
        }
        return jdbc.query("SELECT * FROM outbox WHERE id = ?", (rs, i) -> read(rs), id).stream().findFirst();
    }

    private OutboxEntry read(ResultSet rs) throws SQLException {
        Timestamp nextAttempt = rs.getTimestamp("next_attempt_at");
        Timestamp sent = rs.getTimestamp("sent_at");
        UUID eventId = TimeUuid.fromBytes(rs.getBytes("event_id"));
        try {
            return new OutboxEntry(rs.getLong("id"), eventId, rs.getString("destination"), rs.getString("type"), rs.getLong("aggregate_id"),
                    json.readTree(rs.getString("payload")), OutboxEntry.Status.valueOf(rs.getString("status")), rs.getInt("attempts"),
                    nextAttempt == null ? null : nextAttempt.toInstant(), rs.getString("last_error"),
                    rs.getTimestamp("created_at").toInstant(), sent == null ? null : sent.toInstant());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private String toJson(Object data) {
        try {
            return json.writeValueAsString(data);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(e);
        }
    }
}
