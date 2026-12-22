package io.tanio.common.events;

import io.tanio.common.data.NightlyCheck;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;

/** No event may be dead, and none may wait long: another service would miss something. */
@RequiredArgsConstructor
public class OutboxCheck implements NightlyCheck {

    private static final Duration TOO_LONG = Duration.ofMinutes(10);

    private final Outbox outbox;
    private final Clock clock;

    @Override
    public String name() {
        return "events";
    }

    @Override
    public List<String> problems() {
        List<String> problems = new ArrayList<>();
        for (UndeliveredEvents events : outbox.undelivered()) {
            if (events.getDead() > 0) {
                problems.add(events.getDead() + " dead events for " + events.getReceiver() + ": GET /events?status=DEAD");
            }
            if (events.getWaiting() > 0 && events.getOldest().isBefore(clock.instant().minus(TOO_LONG))) {
                problems.add(events.getWaiting() + " events for " + events.getReceiver() + " wait since " + events.getOldest());
            }
        }
        return problems;
    }
}
