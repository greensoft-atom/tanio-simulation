package io.tanio.loadtest;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

/** What the test players count (load-test.md §3.3). Thread-safe; the report reads it every 10 s. */
final class Meter {

    final AtomicInteger online = new AtomicInteger();
    final LongAdder packetsDown = new LongAdder();
    final LongAdder bytesDown = new LongAdder();
    final LongAdder packetsUp = new LongAdder();
    final LongAdder bytesUp = new LongAdder();
    final LongAdder lifeStarts = new LongAdder();
    /** LifeStarts that may continue a life (a takeover, load-test.md §3.4). */
    final LongAdder maybeLives = new LongAdder();
    final LongAdder logins = new LongAdder();
    final LongAdder plays = new LongAdder();
    /** ms between two packets of one connection */
    final Histogram gaps = new Histogram(2000);
    /** ms a packet comes later than the best one of its connection ({@link Lateness}), up to 20 s */
    final Histogram delays = new Histogram(20_000);
    /** ms between two Inputs of one connection: whether the test program keeps its 50 ms */
    final Histogram steps = new Histogram(2000);
    private final Map<String, LongAdder> events = new ConcurrentHashMap<>();
    private final Map<String, LongAdder> errors = new ConcurrentHashMap<>();

    /** Something that is expected now and then, like a full server during the drain. */
    void event(String kind) {
        events.computeIfAbsent(kind, k -> new LongAdder()).increment();
    }

    /** Something that must not happen: it fails the run. */
    void error(String kind) {
        errors.computeIfAbsent(kind, k -> new LongAdder()).increment();
    }

    Map<String, Long> events() {
        return copy(events);
    }

    Map<String, Long> errors() {
        return copy(errors);
    }

    long errorCount() {
        return errors.values().stream().mapToLong(LongAdder::sum).sum();
    }

    private static Map<String, Long> copy(Map<String, LongAdder> counters) {
        Map<String, Long> copy = new TreeMap<>();
        counters.forEach((k, v) -> copy.put(k, v.sum()));
        return copy;
    }
}
