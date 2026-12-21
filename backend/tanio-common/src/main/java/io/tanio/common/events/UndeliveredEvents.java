package io.tanio.common.events;

import java.time.Instant;
import lombok.Value;

/** The events that one receiver hasn't taken yet, as numbers for the status page. */
@Value
public class UndeliveredEvents {
    String receiver;
    long waiting;
    /** Refused 20 times. Somebody must look at them. */
    long dead;
    Instant oldest;
}
