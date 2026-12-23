package io.tanio.common.events;

import io.tanio.common.data.JobRunner;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * Sends the events of the table "outbox" to one receiver, in lists of up to 100. Every receiver has its own relay, so one
 * that is down doesn't stop the others. All instances of the service look for work, but only one of them sends (JobRunner).
 */
@Slf4j
@RequiredArgsConstructor
public class OutboxRelay {

    /** Small enough that the receiver needs only 1 or 2 seconds: the request may take 10 seconds at most (TanioEvents). */
    private static final int LIST_SIZE = 100;
    /** Longer than the work time plus the last request, so another instance never starts too early. */
    private static final Duration LOCK_TIME = Duration.ofMinutes(1);
    /** Then it stops and starts again half a second later. So the service can be stopped quickly, also with many events. */
    private static final Duration WORK_TIME = Duration.ofSeconds(5);
    private static final Duration PAUSE = Duration.ofSeconds(5);
    /** A receiver that is down this long is an ERROR in the log. Before, a WARN: a restart in a deploy takes 10-40 seconds. */
    private static final Duration ERROR_AFTER = Duration.ofMinutes(2);

    private final String receiver;
    private final List<String> addresses;
    private final Outbox outbox;
    private final RestTemplate http;
    private final JobRunner jobs;
    private final Clock clock;

    private Instant pausedUntil = Instant.EPOCH;
    /** Null while the receiver takes the events. */
    private Instant downSince;
    private boolean downIsError;

    /** The name in tanio.events.receivers. */
    public String receiver() {
        return receiver;
    }

    /** Called twice per second. Without new events it only reads one index. */
    public void run() {
        if (clock.instant().isBefore(pausedUntil)) {
            return;
        }
        try {
            if (!outbox.next(receiver, 1).isEmpty()) {
                jobs.run("outbox:" + receiver, LOCK_TIME, this::sendAll);
            }
        } catch (RuntimeException e) {
            log.error("Relay to {}", receiver, e);
            pause();
        }
    }

    private String sendAll() {
        pause(); // after any error the next try is in 5 seconds
        Instant end = clock.instant().plus(WORK_TIME);
        int sent = 0;
        int refused = 0;
        List<OutboxEntry> entries = outbox.next(receiver, LIST_SIZE);
        while (!entries.isEmpty()) {
            EventReceipt receipt;
            try {
                receipt = post(entries);
            } catch (RestClientException e) {
                return notWorking(e);
            }
            sent += store(entries, receipt);
            refused += receipt.getRefused().size();
            entries = clock.instant().isBefore(end) ? outbox.next(receiver, LIST_SIZE) : new ArrayList<>();
        }
        if (downSince != null) {
            log.info("Receiver {} takes events again", receiver);
            downSince = null;
            downIsError = false;
        }
        pausedUntil = Instant.EPOCH;
        return sent + " sent, " + refused + " refused";
    }

    private EventReceipt post(List<OutboxEntry> entries) {
        EventList list = new EventList(entries.stream().map(OutboxEntry::toEvent).collect(Collectors.toList()));
        RestClientException problem = new RestClientException("No address for " + receiver);
        for (String address : addresses) {
            try {
                EventReceipt receipt = http.postForObject(address + EventController.PATH, list, EventReceipt.class);
                if (receipt != null && receipt.getDone().size() + receipt.getRefused().size() > 0) {
                    return receipt;
                }
                problem = new RestClientException("Empty answer from " + address);
            } catch (RestClientException e) {
                problem = e;
            }
        }
        throw problem;
    }

    /** @return how many events were taken */
    private int store(List<OutboxEntry> entries, EventReceipt receipt) {
        Set<UUID> done = new HashSet<>(receipt.getDone());
        List<OutboxEntry> sent = entries.stream().filter(e -> done.contains(e.getEventId())).collect(Collectors.toList());
        outbox.sent(sent);
        Map<UUID, OutboxEntry> byId = entries.stream().collect(Collectors.toMap(OutboxEntry::getEventId, Function.identity()));
        for (EventReceipt.Refusal refusal : receipt.getRefused()) {
            OutboxEntry entry = byId.get(refusal.getEventId());
            if (outbox.refused(entry, refusal.getReason()) == OutboxEntry.Status.DEAD) {
                log.error("Event {} {} was refused {} times by {} and isn't sent any more: {}",
                        entry.getType(), entry.getId(), Outbox.MAX_ATTEMPTS, receiver, refusal.getReason());
            } else {
                log.warn("Event {} {} was refused by {}: {}", entry.getType(), entry.getId(), receiver, refusal.getReason());
            }
        }
        return sent.size();
    }

    /** Not reachable, or it answers with an error. The events aren't to blame, so this isn't counted as a refusal. */
    private String notWorking(RestClientException e) {
        Instant now = clock.instant();
        if (downSince == null) { // once, not every 5 seconds
            downSince = now;
            log.warn("Receiver {} doesn't take events, trying again every {} s: {}", receiver, PAUSE.getSeconds(), e.getMessage());
        } else if (!downIsError && !now.isBefore(downSince.plus(ERROR_AFTER))) {
            downIsError = true;
            log.error("Receiver {} doesn't take events since {}; the events wait: {}", receiver, downSince, e.getMessage());
        }
        return "FAILED: " + receiver + " doesn't take events: " + e.getMessage();
    }

    private void pause() {
        pausedUntil = clock.instant().plus(PAUSE);
    }
}
