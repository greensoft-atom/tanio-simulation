package io.tanio.gameserver.net;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.WriteBufferWaterMark;
import io.netty.channel.epoll.Epoll;
import io.netty.channel.epoll.EpollEventLoopGroup;
import io.netty.channel.epoll.EpollServerSocketChannel;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.ServerSocketChannel;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolConfig;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.timeout.IdleStateHandler;
import io.netty.util.concurrent.DefaultThreadFactory;
import io.netty.util.concurrent.Future;
import io.tanio.game.protocol.Protocol;
import io.tanio.gameserver.api.InternalApi;
import io.tanio.gameserver.room.RoomManager;
import java.net.InetSocketAddress;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One port for the WebSocket of the players (/ws/game/(node)) and for /internal/** (realtime-and-rooms.md §1, §5.2). Pipeline per
 * connection: HTTP → 10 s read timeout → WebSocket (frames up to 4 KB) → {@link Session}, or {@link InternalHttpHandler}. On Linux
 * the sockets use Netty's epoll (less CPU per packet than Java's NIO, load-test.md §5), elsewhere NIO.
 */
public final class NettyServer {

    private static final Logger log = LoggerFactory.getLogger(NettyServer.class);

    /** A player who can't take this much waiting data is SLOW (game-protocol.md §9). */
    static final int WRITE_LOW_MARK = 128 * 1024;
    static final int WRITE_HIGH_MARK = 256 * 1024;
    static final int MAX_HTTP_BODY = 64 * 1024;
    static final int READ_IDLE_SECONDS = 10;

    private final String bindAddress;
    private final int port;
    private final int ioThreads;
    private final boolean nativeTransport;
    private final String webSocketPath;
    private final RoomManager rooms;
    private final InternalHttpHandler internal;
    private final IoDelay ioDelay;
    private EventLoopGroup acceptGroup;
    private EventLoopGroup ioGroup;
    private Channel serverChannel;

    /**
     * @param bindAddress     127.0.0.1: only nginx and the services of this host reach the port (D191)
     * @param nativeTransport epoll when the system has it (Linux); false: always NIO
     */
    public NettyServer(String bindAddress, int port, int ioThreads, boolean nativeTransport, RoomManager rooms, InternalApi api,
            IoDelay ioDelay, String internalToken) {
        this.bindAddress = bindAddress;
        this.port = port;
        this.ioThreads = ioThreads;
        this.nativeTransport = nativeTransport;
        this.webSocketPath = "/ws/game/" + rooms.node();
        this.rooms = rooms;
        this.internal = new InternalHttpHandler(api, internalToken);
        this.ioDelay = ioDelay;
    }

    public void start() throws InterruptedException {
        boolean epoll = nativeTransport && Epoll.isAvailable();
        Class<? extends ServerSocketChannel> channel = epoll ? EpollServerSocketChannel.class : NioServerSocketChannel.class;
        acceptGroup = epoll ? new EpollEventLoopGroup(1, new DefaultThreadFactory("netty-accept"))
                : new NioEventLoopGroup(1, new DefaultThreadFactory("netty-accept"));
        ioGroup = epoll ? new EpollEventLoopGroup(ioThreads, new DefaultThreadFactory("netty-io"))
                : new NioEventLoopGroup(ioThreads, new DefaultThreadFactory("netty-io"));
        ioDelay.watch(ioGroup);
        acceptGroup.scheduleAtFixedRate(ioDelay::probe, 1, 1, TimeUnit.SECONDS);
        WebSocketServerProtocolConfig webSocket = WebSocketServerProtocolConfig.newBuilder()
                .websocketPath(webSocketPath)
                .maxFramePayloadLength(Protocol.MAX_FIRST_PACKET)
                .handleCloseFrames(true)
                .dropPongFrames(true)
                .handshakeTimeoutMillis(TimeUnit.SECONDS.toMillis(READ_IDLE_SECONDS))
                .build();
        ServerBootstrap bootstrap = new ServerBootstrap()
                .group(acceptGroup, ioGroup)
                .channel(channel)
                .option(ChannelOption.SO_BACKLOG, 1024)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childOption(ChannelOption.WRITE_BUFFER_WATER_MARK, new WriteBufferWaterMark(WRITE_LOW_MARK, WRITE_HIGH_MARK))
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ChannelPipeline p = ch.pipeline();
                        p.addLast(new HttpServerCodec());
                        p.addLast(new HttpObjectAggregator(MAX_HTTP_BODY));
                        p.addLast(new IdleStateHandler(READ_IDLE_SECONDS, 0, 0));
                        p.addLast(new WebSocketServerProtocolHandler(webSocket));
                        p.addLast(new Session(rooms));
                        p.addLast(internal);
                    }
                });
        serverChannel = bootstrap.bind(bindAddress, port).sync().channel();
        log.info("Listening on {} port {}: WebSocket {} and /internal/**, sockets with {}", bindAddress, port(), webSocketPath,
                epoll ? "epoll" : nativeTransport ? "NIO (no epoll here: " + Epoll.unavailabilityCause() + ")" : "NIO");
    }

    /** The port in use; with port 0 (tests) the one the system chose. */
    public int port() {
        return ((InetSocketAddress) serverChannel.localAddress()).getPort();
    }

    /** Closes the port and every connection, at most within the time. */
    /** Closes the port and the connections; all within `waitMillis`. */
    public void stop(long waitMillis) {
        long end = System.currentTimeMillis() + waitMillis;
        if (serverChannel != null) {
            serverChannel.close().awaitUninterruptibly(left(end));
        }
        long quiet = Math.min(200, waitMillis / 4);
        Future<?> io = ioGroup == null ? null : ioGroup.shutdownGracefully(quiet, Math.max(quiet, left(end) / 2), TimeUnit.MILLISECONDS);
        Future<?> accept = acceptGroup == null ? null : acceptGroup.shutdownGracefully(0, quiet, TimeUnit.MILLISECONDS);
        if (io != null) {
            io.awaitUninterruptibly(left(end));
        }
        if (accept != null) {
            accept.awaitUninterruptibly(left(end));
        }
    }

    private static long left(long end) {
        return Math.max(1, end - System.currentTimeMillis());
    }
}
