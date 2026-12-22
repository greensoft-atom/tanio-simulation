package io.tanio.gameserver.net;

import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshakerFactory;
import io.netty.handler.codec.http.websocketx.WebSocketClientProtocolHandler;
import io.netty.handler.codec.http.websocketx.WebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketVersion;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.PacketWriter;
import io.tanio.game.protocol.ServerMessage;
import io.tanio.gameserver.room.FakeConnection;
import java.net.URI;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** A WebSocket client for the tests, written with Netty like the load test will be. */
final class TestSocket implements AutoCloseable {

    private final EventLoopGroup group = new NioEventLoopGroup(1);
    private final BlockingQueue<List<ServerMessage>> packets = new LinkedBlockingQueue<>();
    private final CompletableFuture<Integer> closed = new CompletableFuture<>();
    private final CompletableFuture<Void> gone = new CompletableFuture<>();
    private final Channel channel;

    TestSocket(int port, String path) throws Exception {
        this(port, path, true);
    }

    /** @param answerClose false: a client that doesn't close after the server's Close frame */
    TestSocket(int port, String path, boolean answerClose) throws Exception {
        URI uri = new URI("ws://127.0.0.1:" + port + path);
        CompletableFuture<Void> handshake = new CompletableFuture<>();
        channel = new Bootstrap().group(group).channel(NioSocketChannel.class).handler(new ChannelInitializer<SocketChannel>() {
            @Override
            protected void initChannel(SocketChannel ch) {
                ch.pipeline().addLast(new HttpClientCodec(), new HttpObjectAggregator(65536),
                        new WebSocketClientProtocolHandler(WebSocketClientHandshakerFactory.newHandshaker(uri, WebSocketVersion.V13, null,
                                false, new DefaultHttpHeaders(), 65536), false),
                        new SimpleChannelInboundHandler<WebSocketFrame>() {
                            @Override
                            public void userEventTriggered(ChannelHandlerContext ctx, Object event) {
                                if (event == WebSocketClientProtocolHandler.ClientHandshakeStateEvent.HANDSHAKE_COMPLETE) {
                                    handshake.complete(null);
                                }
                            }

                            @Override
                            protected void channelRead0(ChannelHandlerContext ctx, WebSocketFrame frame) {
                                if (frame instanceof BinaryWebSocketFrame) {
                                    byte[] bytes = ByteBufUtil.getBytes(frame.content());
                                    packets.add(FakeConnection.decode(bytes, bytes.length));
                                } else if (frame instanceof CloseWebSocketFrame) {
                                    closed.complete(((CloseWebSocketFrame) frame).statusCode());
                                    if (answerClose) {
                                        ctx.close();
                                    }
                                }
                            }

                            @Override
                            public void channelInactive(ChannelHandlerContext ctx) {
                                closed.complete(-1);
                                gone.complete(null);
                            }
                        });
            }
        }).connect(uri.getHost(), port).sync().channel();
        handshake.get(5, TimeUnit.SECONDS);
    }

    void send(ClientMessage... messages) {
        PacketWriter w = new PacketWriter(256);
        for (ClientMessage m : messages) {
            m.write(w);
        }
        sendBytes(w.toByteArray());
    }

    void sendBytes(byte[] bytes) {
        channel.writeAndFlush(new BinaryWebSocketFrame(Unpooled.wrappedBuffer(bytes)));
    }

    void sendText(String text) {
        channel.writeAndFlush(new TextWebSocketFrame(text));
    }

    /** The next packet, or null after the time. */
    List<ServerMessage> next(long millis) throws InterruptedException {
        return packets.poll(millis, TimeUnit.MILLISECONDS);
    }

    /** The close status the server sent; −1 if it closed without one. */
    int closeStatus(long millis) throws Exception {
        return closed.get(millis, TimeUnit.MILLISECONDS);
    }

    boolean isOpen() {
        return channel.isActive();
    }

    /** Whether the connection is closed within the time. */
    boolean goneWithin(long millis) throws Exception {
        try {
            gone.get(millis, TimeUnit.MILLISECONDS);
            return true;
        } catch (TimeoutException e) {
            return false;
        }
    }

    @Override
    public void close() {
        channel.close();
        group.shutdownGracefully(0, 100, TimeUnit.MILLISECONDS);
    }
}
