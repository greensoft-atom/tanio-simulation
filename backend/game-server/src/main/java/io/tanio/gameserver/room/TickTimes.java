package io.tanio.gameserver.room;

import java.util.Arrays;

/** The last durations of a repeated piece of work (a room's tick, a worker's round), for the p99 of the status. */
final class TickTimes {

    private final long[] nanos;
    private int next;
    private int count;

    TickTimes(int size) {
        nanos = new long[size];
    }

    void add(long duration) {
        nanos[next] = duration;
        next = (next + 1) % nanos.length;
        count = Math.min(count + 1, nanos.length);
    }

    double p99Millis() {
        if (count == 0) {
            return 0;
        }
        long[] sorted = Arrays.copyOf(nanos, count);
        Arrays.sort(sorted);
        int index = Math.min(count - 1, (int) Math.ceil(count * 0.99) - 1);
        return Math.round(sorted[index] / 10_000.0) / 100.0;
    }
}
