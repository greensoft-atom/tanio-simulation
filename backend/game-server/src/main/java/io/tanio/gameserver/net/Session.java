package io.tanio.gameserver.net;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.http.HttpHeaders;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.util.ReferenceCountUtil;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.MessageType;
import io.tanio.game.protocol.PacketReader;
import io.tanio.game.protocol.PacketWriter;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.ProtocolException;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.gameserver.room.Admission;
import io.tanio.gameserver.room.Connection;
import io.tanio.gameserver.room.Room;
import io.tanio.gameserver.room.RoomManager;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One WebSocket connection of a player (game-protocol.md §2, §10). The I/O thread reads a frame, checks its size and the limits,
 * decodes it and puts the messages into the room's inbox. The room's worker sends the packets with {@link #send}.
 */
final class Session extends ChannelInboundHandlerAdapter implements Connection {

    private static final Logger log = LoggerFactory.getLogger(Session.class);
    private static final AtomicInteger NUMBERS = new AtomicInteger();
    static final long HELLO_TIMEOUT_SECONDS = 5;
    /**
     * After our Close frame the client answers with its own and closes; until then its last inputs are read and dropped. Closing at
     * once would answer those inputs with a TCP reset, and a reset can wipe the Kick before the client reads it (load-test.md §5).
     * A phone on a slow network may need more than a second; the client never waits for this.
     */
    static final long CLOSE_WAIT_MILLIS = 3000;

    private final RoomManager rooms;
    private final int number = NUMBERS.incrementAndGet();
    private final RateLimits limits = new RateLimits();
    private final AtomicLong bytesOut = new AtomicLong();
    private Channel channel;
    private String address = "?";
    private long openedAt;
    private long bytesIn;
    /** Set by Hello; only the I/O thread writes them. */
    private Room room;
    private long accountId;
    private volatile boolean closing;
    /** Leave was read: whatever follows is ignored (I/O thread only). */
    private boolean leaving;

    Session(RoomManager rooms) {
        this.rooms = rooms;
    }

    // ---------------------------------------------------------------- Connection (any thread)

    @Override
    public void send(byte[] packet, int length) {
        if (closing || !channel.isActive()) {
            return;
        }
        ByteBuf buf = channel.alloc().buffer(length);
        buf.writeBytes(packet, 0, length);
        bytesOut.addAndGet(length);
        channel.writeAndFlush(new BinaryWebSocketFrame(buf), channel.voidPromise());
    }

    @Override
    public void close(int status, String reason) {
        if (closing) {
            return;
        }
        closing = true;
        if (!channel.isWritable()) { // a slow player: what waits can't arrive anyway
            channel.close();
            return;
        }
        channel.writeAndFlush(new CloseWebSocketFrame(status, reason)).addListener((ChannelFutureListener) sent -> {
            if (sent.isSuccess()) {
                channel.eventLoop().schedule(() -> channel.close(), CLOSE_WAIT_MILLIS, TimeUnit.MILLISECONDS);
            } else {
                channel.close();
            }
        });
    }

    @Override
    public boolean isWritable() {
        return channel.isWritable();
    }

    @Override
    public String describe() {
        return "#" + number + " " + address;
    }

    // ---------------------------------------------------------------- Netty (I/O thread)

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) {
        channel = ctx.channel();
        openedAt = System.nanoTime();
        if (channel.remoteAddress() instanceof InetSocketAddress) {
            address = ((InetSocketAddress) channel.remoteAddress()).getAddress().getHostAddress();
        }
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object event) throws Exception {
        if (event instanceof WebSocketServerProtocolHandler.HandshakeComplete) {
            address = clientAddress(((WebSocketServerProtocolHandler.HandshakeComplete) event).requestHeaders());
            ctx.executor().schedule(() -> {
                if (room == null && !closing) {
                    kick(Codes.Kick.PROTOCOL_ERROR, "no Hello within " + HELLO_TIMEOUT_SECONDS + " s");
                }
            }, HELLO_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } else if (event instanceof IdleStateEvent) {
            log.debug("Connection {}: nothing received for 10 s, closed", describe());
            ctx.close();
        } else {
            super.userEventTriggered(ctx, event);
        }
    }

    /** nginx sends the address of the player in X-Real-IP; only a local peer may set it. */
    private String clientAddress(HttpHeaders headers) {
        String real = headers.get("X-Real-IP");
        boolean local = channel.remoteAddress() instanceof InetSocketAddress
                && ((InetSocketAddress) channel.remoteAddress()).getAddress().isLoopbackAddress();
        return local && real != null && real.length() <= 45 ? real : address;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (!(msg instanceof WebSocketFrame)) {
            ctx.fireChannelRead(msg);
            return;
        }
        try {
            if (closing || leaving) {
                return;
            }
            WebSocketFrame frame = (WebSocketFrame) msg;
            if (!(frame instanceof BinaryWebSocketFrame) || !frame.isFinalFragment()) {
                kick(Codes.Kick.PROTOCOL_ERROR, "only whole binary frames");
                return;
            }
            ByteBuf content = frame.content();
            int size = content.readableBytes();
            bytesIn += size;
            if (size > (room == null ? Protocol.MAX_FIRST_PACKET : Protocol.MAX_PACKET)) {
                kick(Codes.Kick.PROTOCOL_ERROR, "the packet is too big");
                return;
            }
            read(ByteBufUtil.getBytes(content, content.readerIndex(), size, false));
        } catch (ProtocolException e) {
            kick(Codes.Kick.PROTOCOL_ERROR, e.getMessage());
        } finally {
            ReferenceCountUtil.release(msg);
        }
    }

    private void read(byte[] packet) {
        PacketReader reader = new PacketReader(packet);
        long now = TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
        while (reader.hasMessage() && !closing) {
            int type = reader.nextMessage();
            if (!MessageType.isFromClient(type)) {
                kick(Codes.Kick.PROTOCOL_ERROR, MessageType.name(type) + " is a message of the server");
                return;
            }
            ClientMessage message = ClientMessage.read(type, reader);
            if (message == null) {
                continue; // a type of a newer version
            }
            if (room == null) {
                hello(message);
                continue;
            }
            if (type == MessageType.HELLO) {
                kick(Codes.Kick.PROTOCOL_ERROR, "Hello twice");
                return;
            }
            RateLimits.Verdict verdict = limits.check(type, now);
            if (verdict == RateLimits.Verdict.FLOOD) {
                kick(Codes.Kick.PROTOCOL_ERROR, "too many messages");
                return;
            }
            if (verdict == RateLimits.Verdict.DROP) {
                continue;
            }
            if (type == MessageType.INPUT) {
                room.input(this, accountId, (ClientMessage.Input) message);
            } else {
                room.command(this, accountId, message);
            }
            if (type == MessageType.LEAVE) {
                leaving = true; // the room closes the connection in its next tick
                return;
            }
        }
    }

    private void hello(ClientMessage message) {
        if (!(message instanceof ClientMessage.Hello)) {
            kick(Codes.Kick.PROTOCOL_ERROR, "the first message must be Hello");
            return;
        }
        Admission admission = rooms.admit(this, (ClientMessage.Hello) message);
        if (!admission.isTaken()) {
            log.info("Connection {} refused: {} ({})", describe(), admission.getRefuse(), admission.getText());
            PacketWriter w = new PacketWriter(256);
            new RoomMessages.Refused(admission.getRefuse().code(), admission.getText()).write(w);
            send(w.array(), w.size());
            close(admission.getRefuse().closeStatus(), admission.getRefuse().name());
            return;
        }
        room = admission.getRoom();
        accountId = admission.getAccountId();
    }

    /** Kick from the I/O thread: the room hears it as a lost connection (game-protocol.md §10). */
    private void kick(Codes.Kick reason, String text) {
        log.info("Connection {} kicked: {} ({})", describe(), reason, text);
        PacketWriter w = new PacketWriter(256);
        new RoomMessages.Kick(reason.code(), text).write(w);
        send(w.array(), w.size());
        close(reason.closeStatus(), reason.name());
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        closing = true;
        if (room != null) {
            room.connectionLost(this, accountId);
            log.info("Connection {} closed after {} s: account {}, room {}, {} KB down, {} KB up", describe(),
                    TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - openedAt), accountId, room.id(), bytesOut.get() / 1024,
                    bytesIn / 1024);
        }
        ctx.fireChannelInactive();
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        if (cause instanceof IOException) {
            log.debug("Connection {}: {}", describe(), cause.toString()); // reset by the peer and the like
        } else if (cause instanceof DecoderException) {
            log.info("Connection {} closed: {}", describe(), cause.toString()); // a broken or too big frame: the client's fault
        } else {
            log.warn("Connection {} failed", describe(), cause);
        }
        ctx.close();
    }
}
