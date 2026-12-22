package io.tanio.loadtest;

import io.netty.channel.EventLoopGroup;
import io.netty.channel.epoll.Epoll;
import io.netty.channel.epoll.EpollEventLoopGroup;
import io.netty.channel.epoll.EpollSocketChannel;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.util.InsecureTrustManagerFactory;
import javax.net.ssl.SSLException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** What all test players share: the options, the counters, the Netty threads, the threads for HTTP and for waiting. */
final class Crowd {

    final Options options;
    final Meter meter = new Meter();
    /** epoll on Linux, like the game-server: the test program takes less of the CPU that the servers need. */
    final EventLoopGroup group;
    final Class<? extends SocketChannel> channel;
    /** wss through nginx (--nginx https://…): the dev server's certificate is self-signed, so the test trusts any. Else null. */
    final SslContext tls;
    /** Login, refresh and /play block, so they run here and never on a Netty thread. */
    private final ExecutorService http = Executors.newFixedThreadPool(16, daemon("http"));
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(daemon("timer"));
    /** Counts the players that haven't finished after stop(). */
    final CountDownLatch finished;
    /** From GET /config, for /play. */
    volatile int gameDataVersion;
    /** Set at the drain: until the end, kicks and refusals of a closing room are expected. */
    volatile boolean draining;
    private volatile boolean stopping;

    Crowd(Options options) throws SSLException {
        this.options = options;
        boolean epoll = Epoll.isAvailable();
        this.group = epoll ? new EpollEventLoopGroup(options.threads, daemon("netty"))
                : new NioEventLoopGroup(options.threads, daemon("netty"));
        this.channel = epoll ? EpollSocketChannel.class : NioSocketChannel.class;
        this.tls = options.throughNginx && options.nginx.startsWith("https:")
                ? SslContextBuilder.forClient().trustManager(InsecureTrustManagerFactory.INSTANCE).build() : null;
        this.finished = new CountDownLatch(options.players);
    }

    /** Runs the task on an HTTP thread after the time; at once when the test stops, so nobody waits for nothing. */
    void later(Runnable task, long millis) {
        timer.schedule(() -> http.execute(task), stopping ? 0 : millis, TimeUnit.MILLISECONDS);
    }

    boolean stopping() {
        return stopping;
    }

    /** Every player leaves at its next step, or doesn't start again. */
    void stop() {
        stopping = true;
    }

    void close() {
        http.shutdownNow();
        timer.shutdownNow();
        group.shutdownGracefully(0, 1, TimeUnit.SECONDS);
    }

    private static ThreadFactory daemon(String name) {
        AtomicInteger number = new AtomicInteger();
        return task -> {
            Thread t = new Thread(task, name + "-" + number.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
    }
}
