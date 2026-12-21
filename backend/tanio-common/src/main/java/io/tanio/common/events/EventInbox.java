package io.tanio.common.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.data.TimeUuid;
import io.tanio.common.data.Transactions;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;

/** Takes events of other services. Every event counts once, also if it arrives twice (table "processed_event"). */
@Slf4j
public class EventInbox {

    private final Map<String, EventHandler<?>> handlers = new HashMap<>();
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final Transactions transactions;
    private final Clock clock;

    public EventInbox(List<EventHandler<?>> handlers, JdbcTemplate jdbc, ObjectMapper json, Transactions transactions, Clock clock) {
        handlers.forEach(h -> this.handlers.put(h.type().getSimpleName(), h));
        this.jdbc = jdbc;
        this.json = json;
        this.transactions = transactions;
        this.clock = clock;
    }

    /** One transaction per event, so one bad event doesn't stop the others. */
    public EventReceipt receive(List<Event> events) {
        List<UUID> done = new ArrayList<>();
        List<EventReceipt.Refusal> refused = new ArrayList<>();
        Set<Long> stopped = new HashSet<>();
        for (Event event : events) {
            if (stopped.contains(event.getAggregateId())) {
                continue; // it must wait for the earlier event of the same account
            }
            try {
                transactions.run(() -> handleOnce(event));
                done.add(event.getEventId());
            } catch (RuntimeException e) {
                log.error("Event {} {} of {} can't be handled", event.getType(), event.getEventId(), event.getAggregateId(), e);
                refused.add(new EventReceipt.Refusal(event.getEventId(), e.toString()));
                stopped.add(event.getAggregateId());
            }
        }
        return new EventReceipt(done, refused);
    }

    private void handleOnce(Event event) {
        EventHandler<?> handler = handlers.get(event.getType());
        if (handler == null) {
            throw new IllegalStateException("This service has no handler for " + event.getType());
        }
        int isNew = jdbc.update("INSERT IGNORE INTO processed_event (event_id, type, processed_at) VALUES (?, ?, ?)",
                TimeUuid.toBytes(event.getEventId()), event.getType(), Timestamp.from(clock.instant()));
        if (isNew == 1) {
            handle(handler, event);
        }
    }

    private <T> void handle(EventHandler<T> handler, Event event) {
        try {
            handler.handle(event, json.treeToValue(event.getPayload(), handler.type()));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(e);
        }
    }
}
