package io.tanio.lobby.play.application;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

/** At most one /play per account in 2 s (lobby.md §4.1): a client in a loop can't reserve seats without end. */
@Component
class PlayLimiter {

    static final Duration GAP = Duration.ofSeconds(2);
    private static final int SWEEP_EVERY = 1000;

    private final Map<Long, Instant> lastCalls = new ConcurrentHashMap<>();
    private final AtomicInteger calls = new AtomicInteger();

    /** @return false if the account called less than 2 s ago; the time of a refused call doesn't count */
    boolean tryCall(long accountId, Instant now) {
        if (calls.incrementAndGet() % SWEEP_EVERY == 0) {
            lastCalls.values().removeIf(at -> !now.isBefore(at.plus(GAP)));
        }
        boolean[] allowed = new boolean[1];
        lastCalls.compute(accountId, (id, last) -> {
            allowed[0] = last == null || !now.isBefore(last.plus(GAP));
            return allowed[0] ? now : last;
        });
        return allowed[0];
    }
}
