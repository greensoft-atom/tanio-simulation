package io.tanio.gameserver.config;

import io.tanio.gameserver.net.NettyServer;
import io.tanio.gameserver.result.ResultSpool;
import io.tanio.gameserver.room.RoomManager;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

/**
 * Starts the parts after Spring made them, and stops them in order (realtime-and-rooms.md §11): the rooms end every life with DRAIN
 * and kick the players, the results go into the spool file (they are sent at the next start if ranking can't take them now), then
 * the port closes. All within 10 s (D123): every step gets at most its share, and the whole stop at most {@link #STOP_MILLIS}.
 * If the start fails (the port is taken), everything that started is stopped again, so the process ends instead of hanging.
 */
final class GameServerLifecycle implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(GameServerLifecycle.class);
    static final long STOP_MILLIS = 9000;
    private static final long ROOMS_STOP_MILLIS = 3000;
    private static final long TIMERS_STOP_MILLIS = 1000;
    private static final long NETTY_STOP_MILLIS = 3000;

    private final RoomManager rooms;
    private final ResultSpool spool;
    private final NettyServer netty;
    private final NodeTimers timers;
    private volatile boolean running;

    GameServerLifecycle(RoomManager rooms, ResultSpool spool, NettyServer netty, NodeTimers timers) {
        this.rooms = rooms;
        this.spool = spool;
        this.netty = netty;
        this.timers = timers;
    }

    @Override
    public void start() {
        spool.open();
        try {
            rooms.start();
            timers.node().scheduleAtFixedRate(() -> safely("node timer", rooms::everySecond), 1, 1, TimeUnit.SECONDS);
            timers.results().scheduleWithFixedDelay(() -> safely("spool", spool::runOnce), 1, 1, TimeUnit.SECONDS);
            netty.start();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            stopParts();
            throw new IllegalStateException("interrupted while opening the port", e);
        } catch (Exception e) { // Netty throws the BindException of a taken port without declaring it
            log.error("The start failed ({}); stopping what was started", e.toString());
            stopParts();
            throw e instanceof RuntimeException ? (RuntimeException) e : new IllegalStateException("The game-server can't start: " + e, e);
        }
        running = true;
    }

    @Override
    public void stop() {
        running = false;
        log.info("Stopping: every life ends with DRAIN");
        stopParts();
        log.info("Stopped; {} result files wait in the spool", spool.status().getFiles());
    }

    private void stopParts() {
        long end = System.currentTimeMillis() + STOP_MILLIS;
        try {
            rooms.shutdown(ROOMS_STOP_MILLIS);
            timers.stop(TIMERS_STOP_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        spool.flush();
        netty.stop(Math.max(500, Math.min(NETTY_STOP_MILLIS, end - System.currentTimeMillis())));
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /** A timer task must never throw, or the executor stops running it. */
    private static void safely(String what, Runnable task) {
        try {
            task.run();
        } catch (RuntimeException e) {
            log.error("The {} failed; it runs again in a second", what, e);
        }
    }
}
