package io.tanio.common.events;

import java.util.List;
import java.util.UUID;
import lombok.Value;

/** Answer of POST /internal/events. An event in neither list wasn't tried, because an earlier one of the same account was refused. */
@Value
public class EventReceipt {
    List<UUID> done;
    List<Refusal> refused;

    @Value
    public static class Refusal {
        UUID eventId;
        String reason;
    }
}
