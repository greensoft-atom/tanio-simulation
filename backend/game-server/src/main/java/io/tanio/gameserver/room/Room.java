package io.tanio.gameserver.room;

import io.tanio.game.data.GameData;
import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.MessageType;
import io.tanio.game.protocol.PacketWriter;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.result.EndReason;
import io.tanio.game.ticket.JoinTicket;
import io.tanio.gameserver.bot.Bots;
import io.tanio.gameserver.lobby.GameSwitches;
import io.tanio.gameserver.mode.GameMode;
import io.tanio.gameserver.result.LifeResults;
import io.tanio.gameserver.sim.Simulation;
import io.tanio.gameserver.view.Leaderboard;
import io.tanio.gameserver.view.PacketBuilder;
import io.tanio.gameserver.view.RoomInfo;
import io.tanio.gameserver.view.ViewState;
import io.tanio.gameserver.world.EndedLife;
import io.tanio.gameserver.world.Profile;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One room: a world, its players and the tick (realtime-and-rooms.md §4, §5). Only its worker thread runs {@link #tick()}; the
 * other public methods may be called from any thread and only put a task into the inbox, which the next tick runs first. So the
 * game code has no locks.
 */
public final class Room {

    private static final Logger log = LoggerFactory.getLogger(Room.class);

    static final int GRACE_SECONDS = 30;
    static final long GRACE_TICKS = GRACE_SECONDS * Protocol.TICK_RATE;
    /** Leave in a fight: the tank stays until this long after the last damage by a tank. */
    static final long FIGHT_TICKS = 10L * Protocol.TICK_RATE;
    static final long IDLE_KICK_TICKS = 5L * 60 * Protocol.TICK_RATE;
    static final long DEAD_KICK_TICKS = 2L * 60 * Protocol.TICK_RATE;
    static final int SLOW_KICK_LAG_TICKS = 200;
    static final long EMPTY_CLOSE_TICKS = 60L * Protocol.TICK_RATE;
    static final long SEAT_HOLD_TICKS = JoinTicket.LIFETIME.getSeconds() * Protocol.TICK_RATE;
    private static final int FAILED_TICKS_TO_STOP = 3;
    private static final long SLOW_TICK_LOG_EVERY = 10L * Protocol.TICK_RATE;

    private final String id;
    private final Mode mode;
    private final RoomManager manager;
    private final Clock clock;
    private final World world;
    private final Simulation sim;
    private final Bots bots;
    private final ModeRules rules;
    private final Queue<Runnable> inbox = new ConcurrentLinkedQueue<>();
    private final Map<Long, Player> players = new HashMap<>();
    private final Player[] byTank = new Player[256];
    /** Seats held by reservations: account → the tick when the hold ends. */
    private final Map<Long, Long> held = new HashMap<>();
    private final PacketWriter writer = new PacketWriter(8192);
    private final Leaderboard leaderboard = new Leaderboard();
    private final PacketBuilder packets;
    private final TickTimes tickTimes = new TickTimes(200);
    private final long slowTickNanos;
    private final List<Player> scratch = new ArrayList<>();

    private volatile RoomStatus status;
    private volatile boolean closed;
    /** Ticks since the room closed: its inbox still runs for a second, so late messages get an answer. */
    private int closedTicks;
    private long lastHumanTick;
    private int failedTicks;
    private long lastSlowTickLog = Long.MIN_VALUE / 2;
    private int noticeSeconds = -1;

    Room(String id, Mode mode, long seed, RoomManager manager, Clock clock) {
        this.id = id;
        this.mode = mode;
        this.manager = manager;
        this.clock = clock;
        GameData data = manager.gameData();
        this.rules = data.mode(mode);
        this.world = new World(data, rules, seed);
        this.sim = new Simulation(world, GameMode.of(mode));
        this.bots = new Bots(world, sim);
        this.packets = new PacketBuilder(world, sim.progression(), leaderboard,
                new RoomInfo(id, mode.id(), (int) rules.getMapHalfSize(), data.getVersion(), GRACE_SECONDS));
        this.slowTickNanos = manager.settings().getSlowTickNanos();
        world.now = clock.instant();
        sim.fillNewWorld();
        publishStatus();
    }

    public String id() {
        return id;
    }

    public Mode mode() {
        return mode;
    }

    public boolean isClosed() {
        return closed;
    }

    /** Closed, and the last late messages are answered: the worker drops the room. */
    boolean isGone() {
        return closed && closedTicks > Protocol.TICK_RATE;
    }

    /** The numbers of the last second; never null. */
    public RoomStatus status() {
        return status;
    }

    long seed() {
        return world.seed;
    }

    // ---------------------------------------------------------------- called from other threads: into the inbox

    /**
     * Holds a seat for 30 s for each account that has no tank here (POST /internal/reservations).
     *
     * @param onlyReturning not null while draining or with the mode closed: then every account needs a tank or a held seat here,
     *                      otherwise this is the answer
     * @param withAccount   not null when joining a friend: the friend's tank must be here. The seats are all seats of the room, as for
     *                      every reservation: the soft cap is the lobby's rule for ordinary placements
     */
    void reserve(List<Long> accounts, Reservation.Problem onlyReturning, Long withAccount, CompletableFuture<Reservation> answer) {
        inbox.add(() -> {
            if (!answer.isDone()) { // the caller gave up (ROOM_BUSY): hold nothing
                answer.complete(handleReserve(accounts, onlyReturning, withAccount));
            }
        });
    }

    /** A checked ticket for this room (game-protocol.md §2). */
    void join(Connection connection, JoinTicket ticket, boolean draining) {
        inbox.add(() -> handleJoin(connection, ticket, draining));
    }

    public void input(Connection connection, long accountId, ClientMessage.Input input) {
        inbox.add(() -> handleInput(connection, accountId, input));
    }

    public void command(Connection connection, long accountId, ClientMessage message) {
        inbox.add(() -> handleCommand(connection, accountId, message));
    }

    public void connectionLost(Connection connection, long accountId) {
        inbox.add(() -> handleConnectionLost(connection, accountId));
    }

    /** The account joins another room: its tank here leaves, a running life ends (realtime-and-rooms.md §4). */
    void moveAway(long accountId) {
        inbox.add(() -> handleMoveAway(accountId));
    }

    void kick(long accountId, Codes.Kick reason) {
        inbox.add(() -> handleKick(accountId, reason));
    }

    /** Every player gets Notice: the server stops in so many seconds. */
    void notice(int seconds) {
        inbox.add(() -> noticeSeconds = seconds);
    }

    /** Ends every life with the reason, kicks every player and closes the room (drain, shutdown). */
    void stop(EndReason reason, Codes.Kick kick) {
        inbox.add(() -> stopAll(reason, kick));
    }

    // ---------------------------------------------------------------- the tick (worker thread)

    /** One tick; an error is logged, and 3 in a row stop the room (realtime-and-rooms.md §5.7). */
    void tick() {
        if (closed) {
            runInbox();
            closedTicks++;
            return;
        }
        long start = System.nanoTime();
        try {
            step();
            failedTicks = 0;
        } catch (RuntimeException e) {
            failedTicks++;
            log.error("Room {}: tick {} failed ({} in a row; seed {})", id, world.tick, failedTicks, world.seed, e);
            safely(this::handleEndedLives);
            safely(this::startViewsAgain);
            if (failedTicks >= FAILED_TICKS_TO_STOP) {
                safely(() -> stopAll(EndReason.ROOM_ERROR, Codes.Kick.ROOM_CLOSED));
                if (!closed) {
                    close("after " + failedTicks + " failed ticks");
                }
            }
        }
        long took = System.nanoTime() - start;
        tickTimes.add(took);
        if (took > slowTickNanos && world.tick - lastSlowTickLog >= SLOW_TICK_LOG_EVERY) {
            lastSlowTickLog = world.tick;
            log.warn("Room {}: a tick took {} ms ({} tanks, {} bullets)", id, took / 1_000_000.0, world.tankCount(), world.bullets.size());
        }
    }

    private void step() {
        world.tick++;
        world.now = clock.instant();
        world.events.clear();
        runInbox();
        bots.think();
        sim.step();
        lives();
        send();
        if (world.tick % Protocol.TICK_RATE == 0) {
            everySecond();
        }
    }

    private void runInbox() {
        Runnable task;
        while ((task = inbox.poll()) != null) {
            try {
                task.run();
            } catch (RuntimeException e) {
                log.error("Room {}: a message failed in tick {}", id, world.tick, e);
            }
        }
    }

    /** Step 12: timers of players, bots join and leave (§8), then the lives that ended → LifeEnd and results. */
    private void lives() {
        scratch.clear();
        scratch.addAll(players.values());
        for (Player p : scratch) {
            Tank tank = p.tank;
            long tick = world.tick;
            if (p.leavingInFight) {
                if (tick - tank.lastTankDamageTick >= FIGHT_TICKS) {
                    sim.lives().end(tank, EndReason.LEFT, Codes.KILLER_NONE, null);
                    remove(p, "left after the fight");
                }
            } else if (p.connection == null) {
                if (p.lostAtTick >= 0 && tick - p.lostAtTick >= GRACE_TICKS) {
                    sim.lives().end(tank, EndReason.DISCONNECTED, Codes.KILLER_NONE, null);
                    remove(p, "connection lost for " + GRACE_SECONDS + " s");
                }
            } else if (tank.alive && tick - tank.lastActivityTick >= IDLE_KICK_TICKS) {
                sim.lives().end(tank, EndReason.KICKED, Codes.KILLER_NONE, null);
                sendKick(p.connection, Codes.Kick.IDLE, "idle for 5 minutes");
                remove(p, "idle");
            } else if (!tank.alive && tick - tank.deathTick >= DEAD_KICK_TICKS) {
                sendKick(p.connection, Codes.Kick.IDLE, "dead for 2 minutes");
                remove(p, "dead without respawn");
            } else if (p.view.lag(tick) > SLOW_KICK_LAG_TICKS || !p.connection.isWritable()) {
                log.warn("Room {}: {} is too slow (lag {} ticks), kicked", id, p.connection.describe(), p.view.lag(tick));
                sendKick(p.connection, Codes.Kick.SLOW, "the connection is too slow");
                lose(p);
            }
        }
        GameSwitches switches = manager.switches();
        bots.update(players.size(), connectedPlayers(), held.size(), switches.isBotsEnabled(), switches.getBotsFillTo(), rules.getSeats());
        handleEndedLives();
    }

    private int connectedPlayers() {
        int count = 0;
        for (Player p : players.values()) {
            if (p.tank.connected) {
                count++;
            }
        }
        return count;
    }

    /** Each life at most once: a life that fails here is logged and dropped, so a run after a failed tick sends no result twice. */
    private void handleEndedLives() {
        List<EndedLife> ended = world.events.endedLives;
        for (int i = 0; i < ended.size(); i++) {
            EndedLife life = ended.get(i);
            try {
                Tank tank = life.getTank();
                if (!tank.isBot()) {
                    manager.result(LifeResults.of(life, manager.settings().getNode(), id, mode));
                }
                Player p = byTank[tank.id];
                if (p != null && p.tank == tank) {
                    p.view.lifeEnded(life);
                }
            } catch (RuntimeException e) {
                log.error("Room {}: the end of a life of {} can't be handled", id, life.getTank(), e);
            }
        }
        ended.clear();
    }

    /**
     * After a failed tick the events of that tick were never sent (who joined, left, died, started a life). Every connected player
     * gets a Welcome packet again, with everything, so no client keeps a wrong picture (game-protocol.md §2).
     */
    private void startViewsAgain() {
        for (Player p : players.values()) {
            if (p.connection != null) {
                p.view.restart();
            }
        }
    }

    /** Step 13: one packet for every connected player. */
    private void send() {
        boolean leaderboardDue = world.tick % Leaderboard.EVERY_TICKS == 0;
        if (leaderboardDue) {
            leaderboard.update(world);
        }
        packets.beginTick(noticeSeconds, leaderboardDue);
        noticeSeconds = -1;
        for (int i = 0; i < world.tankIds.size(); i++) {
            Player p = byTank[world.tankIds.get(i)];
            if (p == null || p.connection == null) {
                continue;
            }
            packets.write(writer, p.view, p.tank);
            p.connection.send(writer.array(), writer.size());
        }
    }

    private void everySecond() {
        held.values().removeIf(until -> until <= world.tick);
        if (!players.isEmpty() || !held.isEmpty()) {
            lastHumanTick = world.tick;
        } else if (manager.isDraining() || world.tick - lastHumanTick >= EMPTY_CLOSE_TICKS) {
            close("no player");
            return;
        }
        publishStatus();
    }

    private void publishStatus() {
        int humans = 0;
        int bots = 0;
        long levels = 0;
        List<RoomStatus.Session> sessions = new ArrayList<>(players.size());
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (tank.isBot()) {
                bots++;
            } else {
                humans++;
                levels += tank.level;
                Player p = byTank[tank.id];
                sessions.add(new RoomStatus.Session(tank.accountId(), p != null && p.connection != null));
            }
        }
        status = new RoomStatus(id, mode.name(), humans, bots, held.size(), humans == 0 ? 0 : (int) (levels / humans),
                tickTimes.p99Millis(), sessions);
    }

    // ---------------------------------------------------------------- inbox handlers (worker thread)

    private Reservation handleReserve(List<Long> accounts, Reservation.Problem onlyReturning, Long withAccount) {
        if (closed) {
            return Reservation.refused(Reservation.Problem.ROOM_GONE);
        }
        if (withAccount != null && !players.containsKey(withAccount)) {
            return Reservation.refused(Reservation.Problem.FRIEND_GONE);
        }
        held.values().removeIf(until -> until <= world.tick);
        if (onlyReturning != null) {
            for (Long account : accounts) {
                if (!players.containsKey(account) && !held.containsKey(account)) {
                    return Reservation.refused(onlyReturning);
                }
            }
        }
        int needed = 0;
        for (Long account : accounts) {
            if (!players.containsKey(account) && !held.containsKey(account)) {
                needed++;
            }
        }
        if (players.size() + held.size() + needed > rules.getSeats()) {
            return Reservation.refused(Reservation.Problem.ROOM_FULL);
        }
        for (Long account : accounts) {
            if (!players.containsKey(account)) {
                held.put(account, world.tick + SEAT_HOLD_TICKS);
            }
        }
        lastHumanTick = world.tick;
        return Reservation.held(id, clock.instant().plus(JoinTicket.LIFETIME));
    }

    private void handleJoin(Connection connection, JoinTicket ticket, boolean draining) {
        long account = ticket.getAccountId();
        if (closed) {
            manager.accountLeft(account, this);
            refuse(connection, Codes.Refuse.ROOM_CLOSED, "the room is closed");
            return;
        }
        Player p = players.get(account);
        if (p != null) {
            takeOver(p, connection);
            return;
        }
        boolean hadSeat = held.remove(account) != null;
        if (!hadSeat && (draining || players.size() + held.size() >= rules.getSeats())) {
            manager.accountLeft(account, this);
            refuse(connection, draining ? Codes.Refuse.SERVER_STOPPING : Codes.Refuse.ROOM_CLOSED, "no seat in this room");
            return;
        }
        int tankId = world.freeTankId();
        if (tankId == 0) {
            manager.accountLeft(account, this);
            refuse(connection, Codes.Refuse.ROOM_CLOSED, "no seat in this room");
            return;
        }
        Tank tank = new Tank(tankId, profile(ticket));
        tank.connected = true;
        world.addTank(tank);
        sim.lives().start(tank, 1);
        p = new Player(tank, new ViewState(world.shapes.count(), world.gems.count()), connection, world.tick);
        players.put(account, p);
        byTank[tankId] = p;
        log.info("Room {}: account {} joined as tank {} ({})", id, account, tankId, connection.describe());
    }

    private static Profile profile(JoinTicket ticket) {
        JoinTicket.Look look = ticket.getLook();
        return new Profile(ticket.getAccountId(), false, ticket.getNickname(), ticket.getTag(), ticket.getStars(), look.getAvatar(),
                look.getCannonShape(), look.getSkin(), ticket.getClassMask(), ticket.getBonusPct().toArray());
    }

    /** A new connection of the same account takes the tank over, alive or dead (D115). */
    private void takeOver(Player p, Connection connection) {
        if (p.connection != null && p.connection != connection) {
            sendKick(p.connection, Codes.Kick.DUPLICATE, "the account connected again");
        }
        p.connection = connection;
        p.lostAtTick = -1;
        p.leavingInFight = false;
        p.tank.connected = true;
        p.tank.inputs.clear();
        p.view.restart();
        held.remove(p.accountId());
        log.info("Room {}: account {} took its tank {} over ({})", id, p.accountId(), p.tank.id, connection.describe());
    }

    private void handleInput(Connection connection, long account, ClientMessage.Input input) {
        Player p = players.get(account);
        if (p != null && p.connection == connection) {
            p.tank.inputs.add(input);
            p.view.clientTick(input.getLastTick());
        }
    }

    private void handleCommand(Connection connection, long account, ClientMessage message) {
        Player p = players.get(account);
        if (p == null || p.connection != connection) {
            return;
        }
        Tank tank = p.tank;
        switch (message.type()) {
            case MessageType.ADD_STAT: {
                ClientMessage.AddStat add = (ClientMessage.AddStat) message;
                sim.progression().addStat(tank, add.getStat(), add.getCount());
                break;
            }
            case MessageType.CHOOSE_CLASS:
                sim.progression().chooseClass(tank, ((ClientMessage.ChooseClass) message).getClassId());
                break;
            case MessageType.CHOOSE_BUFF:
                sim.progression().chooseBuff(tank, ((ClientMessage.ChooseBuff) message).getBuffId());
                break;
            case MessageType.RESPAWN:
                if (!tank.alive && rules.isRespawn()) {
                    sim.lives().start(tank, sim.lives().respawnLevel(tank));
                }
                break;
            case MessageType.LEAVE:
                leave(p);
                break;
            case MessageType.PING:
                p.view.pong(((ClientMessage.Ping) message).getClientTime());
                break;
            case MessageType.RESYNC:
                p.view.requestResync();
                break;
            default:
                break;
        }
    }

    /** Leave: the connection closes at once; in a fight the tank stays until 10 s after the last damage (game-protocol.md §2). */
    private void leave(Player p) {
        Connection connection = p.connection;
        p.connection = null;
        p.tank.connected = false;
        p.tank.inputs.clear();
        connection.close(Codes.CLOSE_LEAVE, "leave");
        if (p.tank.alive && world.tick - p.tank.lastTankDamageTick < FIGHT_TICKS) {
            p.leavingInFight = true;
            log.info("Room {}: account {} left during a fight; the tank stays for now", id, p.accountId());
            return;
        }
        sim.lives().end(p.tank, EndReason.LEFT, Codes.KILLER_NONE, null);
        remove(p, "left");
    }

    private void handleConnectionLost(Connection connection, long account) {
        Player p = players.get(account);
        if (p != null && p.connection == connection) {
            lose(p);
        }
    }

    /** The tank stands still for 30 s; a takeover within that time continues the life. */
    private void lose(Player p) {
        log.info("Room {}: account {} lost its connection; the tank waits {} s", id, p.accountId(), GRACE_SECONDS);
        p.connection = null;
        p.lostAtTick = world.tick;
        p.tank.connected = false;
        p.tank.inputs.clear();
    }

    private void handleMoveAway(long account) {
        held.remove(account);
        Player p = players.get(account);
        if (p == null) {
            return;
        }
        sim.lives().end(p.tank, EndReason.LEFT, Codes.KILLER_NONE, null);
        if (p.connection != null) {
            sendKick(p.connection, Codes.Kick.DUPLICATE, "the account joined another room");
        }
        remove(p, "joined another room");
    }

    /** An admin kick or a ban ends the life with KICKED; DUPLICATE (the account plays on another node) ends it with LEFT. */
    private void handleKick(long account, Codes.Kick reason) {
        held.remove(account);
        Player p = players.get(account);
        if (p == null) {
            return;
        }
        boolean duplicate = reason == Codes.Kick.DUPLICATE;
        sim.lives().end(p.tank, duplicate ? EndReason.LEFT : EndReason.KICKED, Codes.KILLER_NONE, null);
        if (p.connection != null) {
            sendKick(p.connection, reason, duplicate ? "the account plays elsewhere"
                    : reason == Codes.Kick.BANNED ? "the account is banned" : "removed by an admin");
        }
        remove(p, "kicked: " + reason);
    }

    private void stopAll(EndReason reason, Codes.Kick kick) {
        if (closed) {
            return;
        }
        held.clear();
        scratch.clear();
        scratch.addAll(players.values());
        String text = kick == Codes.Kick.SERVER_STOP ? "the server stops" : "the room stopped after an error";
        for (Player p : scratch) {
            safely(() -> sim.lives().end(p.tank, reason, Codes.KILLER_NONE, null));
            if (p.connection != null) {
                Connection connection = p.connection;
                safely(() -> sendKick(connection, kick, text));
            }
            safely(() -> remove(p, reason.name()));
        }
        safely(this::handleEndedLives);
        close(reason.name());
    }

    /**
     * No more ticks; the manager forgets the room at once, the worker a second later. A connection that is still open (a player that
     * couldn't be removed after an error) is closed, so nothing waits for a room that no longer ticks.
     */
    private void close(String why) {
        closed = true;
        manager.roomClosed(this);
        for (Player p : players.values()) {
            if (p.connection != null) {
                Connection connection = p.connection;
                p.connection = null;
                safely(() -> connection.close(Codes.Kick.ROOM_CLOSED.closeStatus(), "the room is closed"));
            }
        }
        safely(this::publishStatus);
        log.info("Room {} closed ({}) after {} min", id, why, world.tick / (60 * Protocol.TICK_RATE));
    }

    private void remove(Player p, String why) {
        Tank tank = p.tank;
        players.remove(p.accountId());
        byTank[tank.id] = null;
        lastHumanTick = world.tick;
        world.removeTank(tank);
        manager.accountLeft(p.accountId(), this);
        log.info("Room {}: account {} left after {} s ({})", id, p.accountId(), (world.tick - p.joinedAtTick) / Protocol.TICK_RATE, why);
    }

    // ---------------------------------------------------------------- messages that end a connection

    private void refuse(Connection connection, Codes.Refuse code, String text) {
        writer.reset();
        new RoomMessages.Refused(code.code(), text).write(writer);
        connection.send(writer.array(), writer.size());
        connection.close(code.closeStatus(), text);
    }

    private void sendKick(Connection connection, Codes.Kick reason, String text) {
        writer.reset();
        new RoomMessages.Kick(reason.code(), text).write(writer);
        connection.send(writer.array(), writer.size());
        connection.close(reason.closeStatus(), text);
    }

    private void safely(Runnable work) {
        try {
            work.run();
        } catch (RuntimeException e) {
            log.error("Room {}: cleaning up failed", id, e);
        }
    }

    // ---------------------------------------------------------------- for tests

    World world() {
        return world;
    }

    Simulation simulation() {
        return sim;
    }

    Instant now() {
        return world.now;
    }

    int playerCount() {
        return players.size();
    }

    Iterator<Player> players() {
        return players.values().iterator();
    }
}
