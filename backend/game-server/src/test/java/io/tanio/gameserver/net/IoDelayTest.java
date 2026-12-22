package io.tanio.gameserver.net;

import static org.assertj.core.api.Assertions.assertThat;

import io.netty.channel.DefaultEventLoopGroup;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class IoDelayTest {

    @Test
    void aBusyIoThreadShowsAsDelayUntilItsNextProbe() throws Exception {
        DefaultEventLoopGroup group = new DefaultEventLoopGroup(1);
        try {
            IoDelay delay = new IoDelay();
            delay.watch(group);
            assertThat(delay.millis()).as("no probe yet").isZero();

            CountDownLatch release = new CountDownLatch(1);
            group.next().execute(() -> awaitQuietly(release)); // the I/O thread is busy
            delay.probe();
            delay.probe(); // the first probe still waits: no second one
            Thread.sleep(200);
            assertThat(delay.millis()).as("a probe that still waits counts already").isGreaterThanOrEqualTo(190);

            release.countDown();
            afterQueuedWork(group);
            assertThat(delay.millis()).as("the wait of the last probe stays until the next one").isGreaterThanOrEqualTo(190);

            delay.probe();
            afterQueuedWork(group);
            assertThat(delay.millis()).as("an idle thread").isLessThan(50);
        } finally {
            group.shutdownGracefully(0, 0, TimeUnit.SECONDS).sync();
        }
    }

    /** A task runs after the tasks queued before it: so the probes have arrived. */
    private static void afterQueuedWork(DefaultEventLoopGroup group) throws Exception {
        group.next().submit(() -> { }).get(2, TimeUnit.SECONDS);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
