package io.tanio.common.events;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;
import lombok.Value;

/** Something that happened in one service and that another service must know, as it's sent over HTTP. */
@Value
public class Event {
    /** The receiver uses it to skip an event that arrives twice. */
    UUID eventId;
    /** The simple name of the data class, for example AccountStatusChanged. */
    String type;
    /** The account or guild. Events of the same one arrive in the right order. */
    Long aggregateId;
    Instant occurredAt;
    JsonNode payload;
}
