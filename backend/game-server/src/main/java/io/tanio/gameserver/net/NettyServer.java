package io.tanio.gameserver.net;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.WriteBufferWaterMark;
import io.netty.channel.nio.NioEventLoopGroup;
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
 * connection: HTTP → 10 s read timeout → WebSocket (frames up to 4 KB) → {@link Session}, or {@link InternalHttpHandler}.
 */
public final class NettyServer {

    private static final Logger log = LoggerFactory.getLogger(NettyServer.class);

    /** A player who can't take this much waiting data is SLOW (game-protocol.md §9). */
    static final int WRITE_LOW_MARK = 128 * 1024;
    static final int WRITE_HIGH_MARK = 256 * 1024;
    static final int MAX_HTTP_BODY = 64 * 1024;
    static final int READ_IDLE_SECONDS = 10;

    private final int port;
    private final int ioThreads;
    private final String webSocketPath;
    private final RoomManager rooms;
    private final InternalHttpHandler internal;
    private EventLoopGroup acceptGroup;
    private EventLoopGroup ioGroup;
    private Channel serverChannel;

    public NettyServer(int port, int ioThreads, RoomManager rooms, InternalApi api, String internalToken) {
        this.port = port;
        this.ioThreads = ioThreads;
        this.webSocketPath = "/ws/game/" + rooms.node();
        this.rooms = rooms;
        this.internal = new InternalHttpHandler(api, internalToken);
    }

    public void start() throws InterruptedException {
        acceptGroup = new NioEventLoopGroup(1, new DefaultThreadFactory("netty-accept"));
        ioGroup = new NioEventLoopGroup(ioThreads, new DefaultThreadFactory("netty-io"));
        WebSocketServerProtocolConfig webSocket = WebSocketServerProtocolConfig.newBuilder()
                .websocketPath(webSocketPath)
                .maxFramePayloadLength(Protocol.MAX_FIRST_PACKET)
                .handleCloseFrames(true)
                .dropPongFrames(true)
                .handshakeTimeoutMillis(TimeUnit.SECONDS.toMillis(READ_IDLE_SECONDS))
                .build();
        ServerBootstrap bootstrap = new ServerBootstrap()
                .group(acceptGroup, ioGroup)
                .channel(NioServerSocketChannel.class)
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
        serverChannel = bootstrap.bind(port).sync().channel();
        log.info("Listening on port {}: WebSocket {} and /internal/**", port(), webSocketPath);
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
