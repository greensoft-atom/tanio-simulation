package io.tanio.loadtest;

import java.util.concurrent.TimeUnit;

/**
 * How late the packets of one connection come (load-test.md §3.3, D135). A room ticks every 50 ms, so "arrival time − tick × 50 ms"
 * is the same for every packet that comes on time; a packet that waited somewhere (a busy I/O thread, a late worker) has a larger
 * value. The smallest value of the connection is its "on time". The gap between two packets can't show this: when every packet
 * is 5 s late, they still come 50 ms apart.
 *
 * <p>A room that is more than 2 ticks behind skips the missed ticks (RoomWorker): it pauses, and its ticks then come on a later
 * time without waiting anywhere. The tick of the slow round comes one tick later than the new time, the next one about on it
 * (RoomWorker runs it at once). So after a jump of more than 2 ticks the next packets decide (D194): if they come back to the
 * time before the jump, a queue emptied and the delay was real; if {@link #STEADY_PACKETS} of them stay on one time after
 * coming down, the room paused and that time is "on time". The pause itself shows in the gap between packets.
 */
final class Lateness {

    static final long TICK_NANOS = TimeUnit.MILLISECONDS.toNanos(50);
    /** A packet this much later than the one before starts a jump: a room skips ticks when it is more than 2 ticks behind. */
    static final long JUMP_NANOS = 2 * TICK_NANOS;
    /** After a jump, so many packets on the new time make it a pause of the room. */
    static final int STEADY_PACKETS = 5;
    /** After a jump, a packet this much below the time it came down to is still coming down. */
    static final long CATCH_UP_NANOS = TICK_NANOS / 2;
    private static final long NONE = Long.MIN_VALUE;

    private long best = Long.MAX_VALUE;
    /** The value of the packet before. */
    private long last = NONE;
    /** While a jump isn't decided: the value of the packet before it, else NONE. */
    private long before = NONE;
    /** Since the jump: the value the packets came down to, and the smallest one. */
    private long anchor;
    private long least;
    private int steady;

    /** @return how many ms this packet is later than the connection's best one */
    long packet(long arrivedNanos, long tick) {
        long offset = arrivedNanos - tick * TICK_NANOS;
        if (offset < best) {
            best = offset;
        }
        if (last != NONE && offset - last > JUMP_NANOS) {
            if (before == NONE) {
                before = last; // a second jump before the first one is decided keeps the time before the first
            }
            anchor = offset;
            least = offset;
            steady = 0;
        } else if (before != NONE) {
            least = Math.min(least, offset);
            if (offset < before + JUMP_NANOS) {
                before = NONE; // back on the time before the jump: a queue that emptied, the delay was real
            } else if (offset < anchor - CATCH_UP_NANOS) {
                anchor = offset; // still coming down
                steady = 0;
            } else if (++steady >= STEADY_PACKETS) {
                best = least; // the room paused: its clock moved, not the packets
                before = NONE;
            }
        }
        last = offset;
        return TimeUnit.NANOSECONDS.toMillis(offset - best);
    }
}
