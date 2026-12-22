package io.tanio.gameserver.config;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * The two timer threads of a node: "node-timer" (drain, used tickets, reservation timeouts) and "results" (the spool, which may wait
 * for ranking-service). They are separate, so a slow ranking-service never delays a drain. Daemon threads: they never keep the
 * process alive.
 */
final class NodeTimers {

    private final ScheduledExecutorService node = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "node-timer"));
    private final ScheduledExecutorService results = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "results"));

    private static Thread daemon(Runnable task, String name) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        return thread;
    }

    ScheduledExecutorService node() {
        return node;
    }

    ScheduledExecutorService results() {
        return results;
    }

    /**
     * The node timer stops at once (waiting reservation timeouts are dropped; the port closes anyway). The spool thread may finish
     * its run; if it still waits for ranking-service after `waitMillis`, the stop goes on without it: a file is deleted only after
     * ranking took it, so nothing is lost.
     */
    void stop(long waitMillis) throws InterruptedException {
        node.shutdownNow();
        results.shutdown();
        long end = System.currentTimeMillis() + waitMillis;
        node.awaitTermination(waitMillis, TimeUnit.MILLISECONDS);
        results.awaitTermination(Math.max(1, end - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
    }
}
