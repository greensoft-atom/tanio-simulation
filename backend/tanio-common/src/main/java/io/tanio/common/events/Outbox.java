package io.tanio.common.events;

import io.tanio.common.data.Json;
import io.tanio.common.data.TimeUuid;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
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
    private final Json json;
    private final Clock clock;

    /**
     * Lock the row of the account or guild before: then its events have the right order.
     *
     * @param data one of the event classes in this package, for example AccountStatusChanged
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(Long aggregateId, Object data, String... receivers) {
        publish(TimeUuid.create(clock.instant()), aggregateId, data, receivers);
    }

    /**
     * With an event id that comes from the data, for example the life id of a result: a second publish of the same thing is then
     * skipped by the receiver's inbox.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(UUID id, Long aggregateId, Object data, String... receivers) {
        Instant now = clock.instant();
        byte[] eventId = TimeUuid.toBytes(id);
        for (String receiver : receivers) {
            if (!settings.getReceivers().containsKey(receiver)) {
                throw new IllegalStateException("tanio.events.receivers has no address for " + receiver);
            }
            jdbc.update("INSERT INTO outbox (event_id, destination, type, aggregate_id, payload, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                    eventId, receiver, data.getClass().getSimpleName(), aggregateId, json.write(data), Timestamp.from(now));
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

    /** The events with this status, for the admin page. */
    public PageResponse<OutboxEntry> find(OutboxEntry.Status status, PageQuery page) {
        List<Object> values = receivers();
        String receivers = placeholders(values);
        Collections.addAll(values, status.name(), page.beforeId(), page.rowsToRead());
        List<OutboxEntry> rows = jdbc.query("SELECT * FROM outbox WHERE destination IN (" + receivers + ") AND status = ? AND id < ?"
                + " ORDER BY id DESC LIMIT ?", (rs, i) -> read(rs), values.toArray());
        return page.answer(rows, Function.identity(), OutboxEntry::getId);
    }

    /** What wasn't delivered yet, for the status page. A receiver that took everything isn't in the list. */
    public List<UndeliveredEvents> undelivered() {
        List<Object> receivers = receivers();
        return jdbc.query("SELECT destination, SUM(status IN ('PENDING', 'WAITING')), SUM(status = 'DEAD'), MIN(created_at) FROM outbox"
                + " WHERE destination IN (" + placeholders(receivers) + ") AND status IN ('PENDING', 'WAITING', 'DEAD')"
                + " GROUP BY destination ORDER BY destination",
                (rs, i) -> new UndeliveredEvents(rs.getString(1), rs.getLong(2), rs.getLong(3), rs.getTimestamp(4).toInstant()),
                receivers.toArray());
    }

    /**
     * Both queries above name all receivers, because the index starts with the receiver. Without them MySQL would read the
     * whole table. The empty name is there for a service that has no receivers, because IN () isn't valid SQL.
     */
    private List<Object> receivers() {
        List<Object> result = new ArrayList<>(settings.getReceivers().keySet());
        result.add("");
        return result;
    }

    private static String placeholders(List<Object> values) {
        return String.join(", ", Collections.nCopies(values.size(), "?"));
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
        return new OutboxEntry(rs.getLong("id"), eventId, rs.getString("destination"), rs.getString("type"), rs.getLong("aggregate_id"),
                json.tree(rs.getString("payload")), OutboxEntry.Status.valueOf(rs.getString("status")), rs.getInt("attempts"),
                nextAttempt == null ? null : nextAttempt.toInstant(), rs.getString("last_error"),
                rs.getTimestamp("created_at").toInstant(), sent == null ? null : sent.toInstant());
    }
}
