package io.tanio.common.events;

import java.util.List;
import lombok.Value;

/** Body of POST /internal/events. */
@Value
public class EventList {
    List<Event> events;
}
