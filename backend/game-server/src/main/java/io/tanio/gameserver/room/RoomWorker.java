package io.tanio.gameserver.room;

import io.tanio.game.protocol.Protocol;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One thread that runs a tick of each of its rooms every 50 ms (realtime-and-rooms.md §5.2). A room stays on its worker. When a round
 * ends more than 2 ticks late, the missed ticks are skipped: the game runs slower for a moment instead of catching up in a burst.
 */
final class RoomWorker {

    private static final Logger log = LoggerFactory.getLogger(RoomWorker.class);

    static final long TICK_NANOS = TimeUnit.SECONDS.toNanos(1) / Protocol.TICK_RATE;
    private static final long MAX_LATE_NANOS = 2 * TICK_NANOS;
    private static final long SKIP_LOG_EVERY_NANOS = TimeUnit.SECONDS.toNanos(10);

    private final int number;
    private final Queue<Room> added = new ConcurrentLinkedQueue<>();
    /** Only the worker thread uses this list. */
    private final List<Room> rooms = new ArrayList<>();
    private final AtomicInteger roomCount = new AtomicInteger();
    private final TickTimes roundTimes = new TickTimes(200);
    private volatile int tanks;
    private volatile double roundP99Ms;
    private volatile long lastRoundAt = System.nanoTime();
    private volatile boolean running;
    private Thread thread;
    private int rounds;
    private long lastSkipLog = System.nanoTime() - SKIP_LOG_EVERY_NANOS;

    RoomWorker(int number) {
        this.number = number;
    }

    int number() {
        return number;
    }

    void add(Room room) {
        roomCount.incrementAndGet();
        added.add(room);
    }

    int rooms() {
        return roomCount.get();
    }

    /** Tanks in the rooms of this worker, as of the last second. */
    int tanks() {
        return tanks;
    }

    /** p99 of the time for one round over all rooms, of the last 200 rounds. */
    double roundP99Ms() {
        return roundP99Ms;
    }

    /** Whether the loop ran in the last 5 seconds (GET /internal/health). */
    boolean isAlive(long nowNanos) {
        return !running || nowNanos - lastRoundAt < TimeUnit.SECONDS.toNanos(5);
    }

    /** A daemon thread: a worker that hangs never keeps the process alive after the stop. */
    void start() {
        running = true;
        thread = new Thread(this::loop, "room-worker-" + number);
        thread.setDaemon(true);
        thread.start();
    }

    /** The loop ends after its round; all workers are asked first, then awaited, so they stop at the same time. */
    void requestStop() {
        running = false;
        if (thread != null) {
            LockSupport.unpark(thread);
        }
    }

    void awaitStop(long waitMillis) throws InterruptedException {
        if (thread != null) {
            thread.join(waitMillis);
        }
    }

    void stop(long waitMillis) throws InterruptedException {
        requestStop();
        awaitStop(waitMillis);
    }

    private void loop() {
        long next = System.nanoTime();
        while (running) {
            round();
            long now = System.nanoTime();
            lastRoundAt = now;
            next += TICK_NANOS;
            long late = now - next;
            if (late > MAX_LATE_NANOS) {
                long skipped = late / TICK_NANOS;
                next += skipped * TICK_NANOS;
                if (now - lastSkipLog >= SKIP_LOG_EVERY_NANOS) {
                    lastSkipLog = now;
                    log.warn("Room worker {} is behind: skipped {} ticks ({} rooms, {} tanks, round p99 {} ms)", number, skipped,
                            rooms(), tanks, roundP99Ms);
                }
            }
            long wait;
            while (running && (wait = next - System.nanoTime()) > 0) {
                LockSupport.parkNanos(wait);
            }
        }
        log.info("Room worker {} stopped", number);
    }

    /** One tick of every room. The loop calls it every 50 ms; tests call it directly. */
    void round() {
        Room room;
        while ((room = added.poll()) != null) {
            rooms.add(room);
        }
        long start = System.nanoTime();
        int tankSum = 0;
        for (Iterator<Room> it = rooms.iterator(); it.hasNext(); ) {
            room = it.next();
            try {
                room.tick();
            } catch (Throwable e) { // the room catches its errors; this keeps the other rooms running if even that fails
                log.error("Room worker {}: room {} failed outside its tick", number, room.id(), e);
            }
            if (room.isGone()) {
                it.remove();
                roomCount.decrementAndGet();
            } else {
                tankSum += room.status().getHumans() + room.status().getBots();
            }
        }
        roundTimes.add(System.nanoTime() - start);
        if (++rounds % Protocol.TICK_RATE == 0) {
            tanks = tankSum;
            roundP99Ms = roundTimes.p99Millis();
        }
    }
}
