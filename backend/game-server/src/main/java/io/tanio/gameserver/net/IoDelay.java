package io.tanio.gameserver.net;

import io.netty.util.concurrent.EventExecutor;
import io.netty.util.concurrent.EventExecutorGroup;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * How far the Netty I/O threads are behind (realtime-and-rooms.md §5.2, load-test.md §5, D135). A worker hands every packet to the
 * I/O thread of its connection as a task. When that thread gets more work than it can do, the tasks wait in its queue, and the
 * players of the node get old packets while the gaps between them stay 50 ms. Once a second a probe goes into the queue of each
 * I/O thread and notes how long it waited. The node status shows the longest wait; the lobby places no new players on a node whose
 * I/O is behind.
 */
public final class IoDelay {

    private final List<Probe> probes = new CopyOnWriteArrayList<>();

    /** The I/O threads of a group; {@link #probe()} then sends a probe to each of them. */
    void watch(EventExecutorGroup group) {
        for (EventExecutor loop : group) {
            probes.add(new Probe(loop));
        }
    }

    /** Once a second (the accept thread of the server): a new probe for each I/O thread whose last probe has arrived. */
    void probe() {
        long now = System.nanoTime();
        for (Probe probe : probes) {
            if (!probe.waiting) {
                probe.queuedAt = now;
                probe.waiting = true;
                try {
                    probe.loop.execute(probe::arrived);
                } catch (RejectedExecutionException e) {
                    probe.waiting = false; // the server stops
                }
            }
        }
    }

    /** The longest wait of the last probes, or of a probe that still waits, in ms; 0 before the server runs. */
    public double millis() {
        long now = System.nanoTime();
        long longest = 0;
        for (Probe probe : probes) {
            long wait = probe.lastWaitNanos;
            if (probe.waiting) {
                wait = Math.max(wait, now - probe.queuedAt);
            }
            longest = Math.max(longest, wait);
        }
        return Math.round(longest / (double) TimeUnit.MILLISECONDS.toNanos(1) * 10) / 10.0;
    }

    private static final class Probe {
        final EventExecutor loop;
        /** Written by the accept thread before {@link #waiting}, read after it. */
        volatile long queuedAt;
        volatile boolean waiting;
        volatile long lastWaitNanos;

        Probe(EventExecutor loop) {
            this.loop = loop;
        }

        void arrived() {
            lastWaitNanos = System.nanoTime() - queuedAt;
            waiting = false;
        }
    }
}
