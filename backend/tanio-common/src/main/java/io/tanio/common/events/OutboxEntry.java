package io.tanio.common.events;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;
import lombok.Value;

/** One row of the table "outbox": one event for one receiver. */
@Value
public class OutboxEntry {
    Long id;
    UUID eventId;
    String receiver;
    String type;
    Long aggregateId;
    JsonNode payload;
    Status status;
    int attempts;
    Instant nextAttemptAt;
    String lastError;
    Instant createdAt;
    Instant sentAt;

    public enum Status {
        /** Will be sent at once. */
        PENDING,
        /** Refused by the receiver, tried again at nextAttemptAt. Later events of the same account wait too. */
        WAITING,
        SENT,
        /** Refused 20 times. An admin must look at it. */
        DEAD
    }

    Event toEvent() {
        return new Event(eventId, type, aggregateId, createdAt, payload);
    }
}
