package io.tanio.loadtest;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketClientProtocolHandler;
import io.netty.handler.codec.http.websocketx.WebSocketFrame;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.MessageType;
import io.tanio.game.protocol.PacketReader;
import io.tanio.game.protocol.PacketWriter;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.SelfMessages;
import io.tanio.game.protocol.ServerMessage;
import io.tanio.game.protocol.Values;
import io.tanio.game.protocol.ViewMessages;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/**
 * One WebSocket connection of a {@link Phone}, from Hello to the close (load-test.md §3.2). Everything here runs on the Netty
 * thread of the connection, so nothing needs a lock. It reads every message of every packet with the classes of tanio-game.
 */
final class Session extends SimpleChannelInboundHandler<WebSocketFrame> {

    private static final long STEP_MS = 50;
    /** Steps that come closer than this after a late one are dropped: a phone doesn't make up lost time (game-protocol.md §8.2). */
    private static final long STEP_MIN_NANOS = TimeUnit.MILLISECONDS.toNanos(25);
    /** AddStat and ChooseClass at most this often: the server takes 10 commands per second (game-protocol.md §10). */
    private static final long COMMAND_EVERY_NANOS = TimeUnit.MILLISECONDS.toNanos(250);
    /** A Leave waits this long for the LifeStart of a Respawn already sent, so no life starts that the player never sees. */
    private static final long RESPAWN_ANSWER_NANOS = TimeUnit.SECONDS.toNanos(1);
    /** Other tanks farther away than this aren't aimed at: the bullets don't fly so far. */
    private static final double AIM_RANGE = 40;
    /** Near the edge of the map a player turns to the middle. */
    private static final double EDGE = 15;

    private final Phone phone;
    private final Meter meter;
    private final String ticket;
    /** The node of the connection: only its drain makes kicks and refusals expected. */
    private final int node;
    private ChannelHandlerContext ctx;
    private ScheduledFuture<?> stepper;
    private long sessionEnd;
    private boolean welcomed;
    private boolean leaving;
    /** Kick or Refused came: the close that follows is expected. */
    private boolean told;
    private long lastPacket;
    private long lastStep;
    private long nextCommand;
    private boolean respawnPlanned;
    /** When the Respawn was sent whose LifeStart hasn't come yet; 0: none. */
    private long respawnSentAt;
    /** While a packet with a Welcome is read: its LifeStart may continue a life (a takeover). */
    private boolean inWelcomePacket;
    /** The Welcome is for the room and tank of the phone's last connection, whose life was open then. */
    private boolean maybeTakeover;

    // What the player knows of the room, only from the packets.
    private int seq;
    private int lastTick;
    private final Lateness lateness = new Lateness();
    /** When the packet that is being read arrived. */
    private long packetNanos;
    private String roomId;
    private int ownTankId = -1;
    private boolean alive;
    private double x;
    private double z;
    private double mapHalf = 100;
    private final Map<Integer, double[]> tanks = new HashMap<>();
    private int unspentPoints;
    private List<Integer> classChoice = Collections.emptyList();
    private double heading;
    private long nextTurn;

    Session(Phone phone, String ticket, int node) {
        this.phone = phone;
        this.meter = phone.crowd.meter;
        this.ticket = ticket;
        this.node = node;
    }

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object event) {
        if (event == WebSocketClientProtocolHandler.ClientHandshakeStateEvent.HANDSHAKE_COMPLETE) {
            send(new ClientMessage.Hello(Protocol.VERSION, ticket, Phone.CLIENT_VERSION));
        }
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, WebSocketFrame frame) {
        if (frame instanceof BinaryWebSocketFrame) {
            byte[] packet = ByteBufUtil.getBytes(frame.content());
            meter.packetsDown.increment();
            meter.bytesDown.add(packet.length);
            long now = System.nanoTime();
            if (lastPacket != 0) {
                meter.gaps.add(TimeUnit.NANOSECONDS.toMillis(now - lastPacket));
            }
            lastPacket = now;
            packetNanos = now;
            read(packet);
        } else if (frame instanceof CloseWebSocketFrame) {
            int status = ((CloseWebSocketFrame) frame).statusCode();
            if (!leaving && !told) {
                meter.error("closed by the server with " + status + " and no Kick");
                told = true;
            }
            // answer and close, as the WebSocket library of a phone does: the server waits for this (game-protocol.md §10)
            ctx.writeAndFlush(status > 0 ? new CloseWebSocketFrame(status, null) : new CloseWebSocketFrame())
                    .addListener(ChannelFutureListener.CLOSE);
        } else {
            meter.error("a frame that isn't binary: " + frame.getClass().getSimpleName());
        }
    }

    private void read(byte[] packet) {
        PacketReader reader = new PacketReader(packet);
        try {
            while (reader.hasMessage()) {
                int type = reader.nextMessage();
                ServerMessage message = ServerMessage.read(type, reader);
                if (message == null || message instanceof ServerMessage.Unknown) {
                    meter.error("unknown message type " + MessageType.name(type));
                } else {
                    apply(message);
                }
            }
        } catch (RuntimeException e) {
            meter.error("protocol: " + e.getClass().getSimpleName() + " " + e.getMessage());
            told = true; // the close that follows is ours
            ctx.close();
        } finally {
            inWelcomePacket = false;
        }
    }

    private void apply(ServerMessage m) {
        switch (m.type()) {
            case MessageType.WELCOME:
                welcome((RoomMessages.Welcome) m);
                break;
            case MessageType.TICK:
                long tick = ((RoomMessages.Tick) m).getTick();
                lastTick = (int) (tick & 0xFFFF);
                meter.delays.add(lateness.packet(packetNanos, tick));
                break;
            case MessageType.VIEW_RESET:
                tanks.clear();
                break;
            case MessageType.TANK_ENTER:
                for (ViewMessages.TankEntry e : ((ViewMessages.TankEnter) m).getTanks()) {
                    tanks.put(e.getId(), new double[] {Values.posToUnits(e.getX()), Values.posToUnits(e.getZ())});
                }
                break;
            case MessageType.TANK_UPDATE:
                for (ViewMessages.TankChange c : ((ViewMessages.TankUpdate) m).getTanks()) {
                    move(c);
                }
                break;
            case MessageType.TANK_LEAVE:
                for (int id : ((ViewMessages.TankLeave) m).getIds()) {
                    tanks.remove(id);
                }
                break;
            case MessageType.SELF_MOTION:
                x = ((SelfMessages.SelfMotion) m).getX();
                z = ((SelfMessages.SelfMotion) m).getZ();
                break;
            case MessageType.SELF_STATE:
                SelfMessages.SelfState state = (SelfMessages.SelfState) m;
                if (state.getSkillPoints() != null) {
                    unspentPoints = state.getSkillPoints().getUnspent();
                }
                if (state.getClassChoice() != null) {
                    classChoice = state.getClassChoice();
                }
                break;
            case MessageType.LIFE_START:
                lifeStart();
                break;
            case MessageType.LIFE_END:
                alive = false;
                planRespawn();
                break;
            case MessageType.REFUSED:
                RoomMessages.Refused refused = (RoomMessages.Refused) m;
                told = true;
                closing("refused " + refuseName(refused.getCode()), refused.getCode() == Codes.Refuse.SERVER_STOPPING.code());
                break;
            case MessageType.KICK:
                RoomMessages.Kick kick = (RoomMessages.Kick) m;
                told = true;
                closing("kick " + kickName(kick.getReason()), kick.getReason() == Codes.Kick.SERVER_STOP.code());
                break;
            default:
                break; // shapes, gems, bullets, the roster and the room's board: read, but not needed to play
        }
    }

    /**
     * The Welcome packet says LifeStart whenever the tank is alive, also when this connection takes over a life that goes on
     * (game-protocol.md §7). So: a LifeStart while alive is the same life; one in the Welcome for the room and tank of the last
     * connection, whose life was open, may be the same life; every other one is a new life (load-test.md §3.4).
     */
    private void lifeStart() {
        respawnSentAt = 0;
        if (alive) {
            return;
        }
        alive = true;
        if (inWelcomePacket && maybeTakeover) {
            phone.maybeLives.incrementAndGet();
            meter.maybeLives.increment();
        } else {
            phone.lifeStarts.incrementAndGet();
            meter.lifeStarts.increment();
        }
    }

    private void welcome(RoomMessages.Welcome w) {
        inWelcomePacket = true;
        roomId = w.getRoomId();
        ownTankId = w.getYourTankId();
        mapHalf = w.getMapHalfSize();
        tanks.clear();
        if (welcomed) {
            return; // again on the same connection after a failed tick (game-protocol.md §7): the view starts again, nothing else
        }
        welcomed = true;
        maybeTakeover = phone.takeLastOpenLife(roomId, ownTankId);
        meter.online.incrementAndGet();
        long now = System.nanoTime();
        sessionEnd = now + TimeUnit.SECONDS.toNanos(ThreadLocalRandom.current().nextLong(120, 900));
        stepper = ctx.executor().scheduleAtFixedRate(this::safeStep, STEP_MS, STEP_MS, TimeUnit.MILLISECONDS);
    }

    private void move(ViewMessages.TankChange c) {
        double[] at = tanks.get(c.getId());
        if (at == null) {
            meter.error("TankUpdate of a tank that isn't in the view");
            return;
        }
        if (c.getX() != null) {
            at[0] = Values.posToUnits(c.getX());
            at[1] = Values.posToUnits(c.getZ());
        } else if (c.getDx() != null) {
            at[0] += Values.posToUnits(c.getDx());
            at[1] += Values.posToUnits(c.getDz());
        }
    }

    /** A kick or refusal: expected when the drained node stops (Kick SERVER_STOP, Refused SERVER_STOPPING), an error otherwise. */
    private void closing(String what, boolean byDrain) {
        if (byDrain && node == phone.crowd.options.drainNode && phone.crowd.draining) {
            meter.event(what + " (drain)");
        } else {
            meter.error(what);
        }
    }

    private static String refuseName(int code) {
        for (Codes.Refuse r : Codes.Refuse.values()) {
            if (r.code() == code) {
                return r.name();
            }
        }
        return String.valueOf(code);
    }

    private static String kickName(int code) {
        for (Codes.Kick k : Codes.Kick.values()) {
            if (k.code() == code) {
                return k.name();
            }
        }
        return String.valueOf(code);
    }

    /** A failed step would end the timer without a word; this counts it and closes. */
    private void safeStep() {
        try {
            step();
        } catch (RuntimeException e) {
            meter.error("step: " + e.getClass().getSimpleName() + " " + e.getMessage());
            stepper.cancel(false);
            told = true;
            ctx.close();
        }
    }

    /** Every 50 ms, like the phone's game loop: one Input, and now and then a skill point or a class. */
    private void step() {
        long now = System.nanoTime();
        if (lastStep != 0 && now - lastStep < STEP_MIN_NANOS) {
            return; // a late timer runs the missed steps at once: drop them
        }
        if (lastStep != 0) {
            meter.steps.add(TimeUnit.NANOSECONDS.toMillis(now - lastStep));
        }
        lastStep = now;
        boolean respawnOpen = respawnSentAt != 0 && now - respawnSentAt < RESPAWN_ANSWER_NANOS;
        if ((phone.crowd.stopping() || now >= sessionEnd) && !respawnOpen) {
            leave();
            return;
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        PacketWriter w = new PacketWriter(64);
        if (alive && now >= nextCommand) {
            if (!classChoice.isEmpty()) {
                new ClientMessage.ChooseClass(classChoice.get(random.nextInt(classChoice.size()))).write(w);
                classChoice = Collections.emptyList();
                nextCommand = now + COMMAND_EVERY_NANOS;
            } else if (unspentPoints > 0) {
                new ClientMessage.AddStat(random.nextInt(8), 1).write(w);
                unspentPoints--; // SelfState tells the true number
                nextCommand = now + COMMAND_EVERY_NANOS;
            }
        }
        if (now >= nextTurn) {
            heading = Math.abs(x) > mapHalf - EDGE || Math.abs(z) > mapHalf - EDGE ? Math.atan2(-x, -z) : random.nextDouble(2 * Math.PI);
            nextTurn = now + TimeUnit.MILLISECONDS.toNanos(random.nextLong(2_000, 4_000));
        }
        double aim = heading;
        double nearest = AIM_RANGE * AIM_RANGE;
        for (double[] t : tanks.values()) {
            double dx = t[0] - x;
            double dz = t[1] - z;
            if (dx * dx + dz * dz < nearest) {
                nearest = dx * dx + dz * dz;
                aim = Math.atan2(dx, dz); // clockwise from +z, like the server
            }
        }
        int moveX = (int) Math.round(Math.sin(heading) * 127);
        int moveZ = (int) Math.round(Math.cos(heading) * 127);
        new ClientMessage.Input(seq++ & 0xFFFF, lastTick, moveX, moveZ, Values.ang16(aim), ClientMessage.Input.FIRE).write(w);
        send(w.toByteArray());
    }

    /** Death: Respawn after 3–10 s, unless the session ends first. One plan at a time (a repeated Welcome repeats LifeEnd). */
    private void planRespawn() {
        if (leaving || respawnPlanned) {
            return;
        }
        respawnPlanned = true;
        ctx.executor().schedule(this::respawn, ThreadLocalRandom.current().nextLong(3_000, 10_000), TimeUnit.MILLISECONDS);
    }

    private void respawn() {
        respawnPlanned = false;
        boolean ending = phone.crowd.stopping() || System.nanoTime() >= sessionEnd;
        if (!leaving && !ending && !alive && ctx.channel().isActive()) {
            respawnSentAt = System.nanoTime();
            send(new ClientMessage.Respawn());
        }
    }

    /** Ends the session like the player's Leave button; the server closes the connection with 1000. */
    private void leave() {
        if (leaving) {
            return;
        }
        leaving = true;
        stepper.cancel(false);
        send(new ClientMessage.Leave());
        ctx.executor().schedule(() -> {
            if (ctx.channel().isActive()) {
                meter.error("no close within 3 s after Leave");
                ctx.close();
            }
        }, 3, TimeUnit.SECONDS);
    }

    private void send(ClientMessage message) {
        PacketWriter w = new PacketWriter(Protocol.MAX_FIRST_PACKET);
        message.write(w);
        send(w.toByteArray());
    }

    private void send(byte[] packet) {
        meter.packetsUp.increment();
        meter.bytesUp.add(packet.length);
        ctx.writeAndFlush(new BinaryWebSocketFrame(Unpooled.wrappedBuffer(packet)));
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        if (stepper != null) {
            stepper.cancel(false);
        }
        if (welcomed) {
            meter.online.decrementAndGet();
            // alive at the close: the tank may stay (a fight, a lost connection), and the next Welcome may take it over
            phone.lastOpenLife(alive ? roomId : null, ownTankId);
        }
        if (leaving) {
            phone.sessionLeft();
        } else {
            if (!told) {
                meter.error("connection lost without Kick or close");
            }
            phone.sessionLost();
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        meter.error("socket: " + cause.getClass().getSimpleName());
        ctx.close();
    }
}
