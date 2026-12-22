package io.tanio.loadtest;

import java.util.concurrent.TimeUnit;

/**
 * How late the packets of one connection come (load-test.md §3.3, D135). A room ticks every 50 ms, so "arrival time − tick × 50 ms"
 * is the same for every packet that comes on time; a packet that waited somewhere (a busy I/O thread, a late worker) has a larger
 * value. The smallest value of the connection is its "on time". The gap between two packets can't show this: when every packet
 * is 5 s late, they still come 50 ms apart.
 */
final class Lateness {

    static final long TICK_NANOS = TimeUnit.MILLISECONDS.toNanos(50);

    private long best = Long.MAX_VALUE;

    /** @return how many ms this packet is later than the connection's best one */
    long packet(long arrivedNanos, long tick) {
        long offset = arrivedNanos - tick * TICK_NANOS;
        if (offset < best) {
            best = offset;
        }
        return TimeUnit.NANOSECONDS.toMillis(offset - best);
    }
}
