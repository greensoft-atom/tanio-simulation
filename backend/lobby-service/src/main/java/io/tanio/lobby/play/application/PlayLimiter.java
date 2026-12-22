package io.tanio.lobby.play.application;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

/**
 * At most one /play per account in 2 s, and never two at the same time (lobby.md §4.1): a client in a loop can't reserve seats
 * without end, and two calls can't sign tickets for two nodes (D132). A /play may take longer than 2 s when nodes are slow.
 */
@Component
class PlayLimiter {

    static final Duration GAP = Duration.ofSeconds(2);
    private static final int SWEEP_EVERY = 1000;

    private final Map<Long, Instant> lastCalls = new ConcurrentHashMap<>();
    private final Set<Long> running = ConcurrentHashMap.newKeySet();
    private final AtomicInteger calls = new AtomicInteger();

    /**
     * @return false if the account called less than 2 s ago, or its call still runs; the time of a refused call doesn't count.
     *         After true, {@link #finished} must follow.
     */
    boolean tryCall(long accountId, Instant now) {
        if (calls.incrementAndGet() % SWEEP_EVERY == 0) {
            lastCalls.values().removeIf(at -> !now.isBefore(at.plus(GAP)));
        }
        boolean[] allowed = new boolean[1];
        lastCalls.compute(accountId, (id, last) -> {
            allowed[0] = (last == null || !now.isBefore(last.plus(GAP))) && running.add(accountId);
            return allowed[0] ? now : last;
        });
        return allowed[0];
    }

    /**
     * For the members of a party besides the leader (lobby.md §10): only "not at the same time"; their own 2 s don't count, as they
     * didn't call. After true, {@link #finished} must follow.
     */
    boolean tryRun(long accountId) {
        return running.add(accountId);
    }

    void finished(long accountId) {
        running.remove(accountId);
    }
}
