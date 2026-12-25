package io.tanio.gameserver.room;

import io.tanio.game.data.GameData;
import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.result.EndReason;
import io.tanio.game.result.LifeResult;
import io.tanio.game.ticket.JoinTicket;
import io.tanio.game.ticket.TicketCodec;
import io.tanio.game.ticket.TicketException;
import io.tanio.gameserver.lobby.GameSwitches;
import io.tanio.gameserver.match.Lineup;
import io.tanio.gameserver.mode.GameMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The rooms of this node (realtime-and-rooms.md §4): reservations, the Hello checks, the index account → room (one tank per account,
 * D115), kicks and the drain. The methods may be called from any thread; a room's state is changed only by its worker.
 */
public final class RoomManager {

    private static final Logger log = LoggerFactory.getLogger(RoomManager.class);

    public enum State {
        /** Takes players. */
        OPEN,
        /** No new reservations; running rooms play on until they're empty or the drain ends (§4). */
        DRAINING,
        /** The drain ended or the server stops: no rooms, no players. */
        STOPPED
    }

    /** A worker whose rounds take longer gets no new rooms while another worker is faster. */
    private static final double SLOW_WORKER_MS = 40;
    /** All workers together get this long to finish their round at the stop. */
    private static final long WORKER_STOP_MILLIS = 1000;
    /** A used ticket id is kept this long after the ticket expired; it can't be used after it anyway. */
    private static final Duration USED_TICKET_KEEP = Duration.ofMinutes(1);
    /** A kick is kept until every ticket issued before it expired, with the same margin. */
    private static final Duration KICK_KEEP = JoinTicket.LIFETIME.plus(USED_TICKET_KEEP);
    private static final int NOTICE_EARLY_SECONDS = 5 * 60;
    private static final int NOTICE_LATE_SECONDS = 60;

    private final NodeSettings settings;
    private final GameData data;
    private final TicketCodec tickets;
    private final Clock clock;
    private final Consumer<LifeResult> results;
    private final Set<Mode> playable;
    private final RoomWorker[] workers;
    private final Map<String, Room> rooms = new ConcurrentHashMap<>();
    private final Map<Long, Room> accountRooms = new ConcurrentHashMap<>();
    private final Map<String, Instant> usedTickets = new ConcurrentHashMap<>();
    /** Account → when it was last kicked; its tickets issued up to then are refused (D132). */
    private final Map<Long, Instant> kickedAt = new ConcurrentHashMap<>();
    private final AtomicInteger roomNumbers = new AtomicInteger();
    /** The seed of each new room; the tests set a fixed sequence, so a failed test runs the same world again. */
    private volatile LongSupplier seeds = () -> ThreadLocalRandom.current().nextLong();
    private final Object roomCreation = new Object();

    private volatile State state = State.OPEN;
    private volatile Instant drainEndsAt;
    private volatile GameSwitches switches;
    /** Used only by the node timer: which Notice went out. */
    private boolean earlyNoticeSent;
    private boolean lateNoticeSent;

    public RoomManager(NodeSettings settings, GameData data, TicketCodec tickets, Clock clock, Consumer<LifeResult> results) {
        this.settings = settings;
        this.data = data;
        this.tickets = tickets;
        this.clock = clock;
        this.results = results;
        Set<Mode> modes = EnumSet.noneOf(Mode.class);
        for (Mode mode : data.modes()) {
            if (GameMode.isBuilt(mode)) {
                modes.add(mode);
            }
        }
        this.playable = Collections.unmodifiableSet(modes);
        this.switches = GameSwitches.defaults(playable);
        this.workers = new RoomWorker[settings.getWorkers()];
        for (int i = 0; i < workers.length; i++) {
            workers[i] = new RoomWorker(i + 1);
        }
    }

    // ---------------------------------------------------------------- start and stop

    public void start() {
        for (RoomWorker worker : workers) {
            worker.start();
        }
        log.info("Node {}: {} room workers, at most {} rooms, modes {}", settings.getNode(), workers.length, settings.getMaxRooms(),
                playable);
    }

    /**
     * The server stops (systemctl stop): every life ends with DRAIN, every player gets Kick SERVER_STOP. Waits until the rooms are
     * closed, then stops the workers.
     */
    public void shutdown(long waitMillis) throws InterruptedException {
        synchronized (roomCreation) {
            state = State.STOPPED;
        }
        for (Room room : rooms.values()) {
            room.stop(EndReason.DRAIN, Codes.Kick.SERVER_STOP);
        }
        long end = System.currentTimeMillis() + waitMillis;
        while (!rooms.isEmpty() && System.currentTimeMillis() < end) {
            Thread.sleep(20);
        }
        if (!rooms.isEmpty()) {
            log.warn("Node {}: {} rooms didn't close in time; their running lives are lost", settings.getNode(), rooms.size());
        }
        for (RoomWorker worker : workers) {
            worker.requestStop();
        }
        long workersEnd = System.currentTimeMillis() + WORKER_STOP_MILLIS;
        for (RoomWorker worker : workers) {
            worker.awaitStop(Math.max(1, workersEnd - System.currentTimeMillis()));
        }
    }

    // ---------------------------------------------------------------- calls of the lobby (internal API)

    public CompletableFuture<Reservation> reserve(Mode mode, String roomId, List<Long> accountIds) {
        return reserve(mode, roomId, accountIds, null);
    }

    public CompletableFuture<Reservation> reserve(Mode mode, String roomId, List<Long> accountIds, Long withAccount) {
        return reserve(mode, roomId, accountIds, withAccount, null);
    }

    /**
     * Holds seats for the accounts: in the room, or in a new room without a room id. The answer comes from the room's worker within
     * a tick; the caller should give up after a few seconds.
     *
     * @param withAccount joining a friend (lobby.md §10): the friend must have a tank in the room; null for an ordinary placement
     * @param lineup      a new guild match room (D174): no roomId or withAccount, accountIds those of the lineup. A guild mode has no
     *                    other new rooms; into its room come only the accounts of its lineup. Null for every other reservation
     * @throws IllegalArgumentException for a lineup without a guild mode or a new room, or a new room of a guild mode without one
     */
    public CompletableFuture<Reservation> reserve(Mode mode, String roomId, List<Long> accountIds, Long withAccount, Lineup lineup) {
        if (lineup != null ? !mode.isClosed() || roomId != null || withAccount != null : mode.isClosed() && roomId == null) {
            throw new IllegalArgumentException("A lineup opens a new room of a guild mode, and only a lineup does (" + mode + ")");
        }
        State now = state;
        if (now == State.STOPPED) {
            return done(Reservation.Problem.NODE_DRAINING);
        }
        // While draining or with the mode closed, only accounts with a tank or a held seat in the room may come back (D131, D132).
        // The room's worker decides that: only it knows its players and holds for sure.
        Reservation.Problem onlyReturning = now != State.OPEN ? Reservation.Problem.NODE_DRAINING
                : !playable.contains(mode) || !switches.isOpen(mode) ? Reservation.Problem.MODE_CLOSED : null;
        Room room;
        if (roomId == null) {
            if (onlyReturning != null) {
                return done(onlyReturning);
            }
            if (lineup != null && (lineup.sides().size() < mode.fewestSides() || lineup.sides().size() > mode.teams()
                    || lineup.largestSide() > data.mode(mode).getTeams().getSeatsPerTeam())) {
                return done(Reservation.Problem.ROOM_FULL);
            }
            synchronized (roomCreation) {
                if (state != State.OPEN) { // the stop may have come since the check above
                    return done(Reservation.Problem.NODE_DRAINING);
                }
                if (rooms.size() >= settings.getMaxRooms()) {
                    return done(Reservation.Problem.ROOM_LIMIT);
                }
                room = new Room(settings.getNode() + "-" + roomNumbers.incrementAndGet(), mode, seeds.getAsLong(), this, clock, lineup);
                rooms.put(room.id(), room);
                RoomWorker worker = chooseWorker();
                worker.add(room);
                log.info("Room {} opened ({}, worker {}, seed {})", room.id(), mode, worker.number(), room.seed());
            }
        } else {
            room = rooms.get(roomId);
            if (room == null || room.isClosed() || room.mode() != mode) {
                return done(Reservation.Problem.ROOM_GONE);
            }
        }
        CompletableFuture<Reservation> answer = new CompletableFuture<>();
        room.reserve(new ArrayList<>(accountIds), onlyReturning, withAccount, answer);
        return answer;
    }

    private static CompletableFuture<Reservation> done(Reservation.Problem problem) {
        return CompletableFuture.completedFuture(Reservation.refused(problem));
    }

    /** The fastest worker with the fewest tanks, then the fewest rooms. */
    private RoomWorker chooseWorker() {
        RoomWorker best = workers[0];
        for (int i = 1; i < workers.length; i++) {
            RoomWorker w = workers[i];
            boolean wSlow = w.roundP99Ms() > SLOW_WORKER_MS;
            boolean bestSlow = best.roundP99Ms() > SLOW_WORKER_MS;
            if (wSlow != bestSlow) {
                if (!wSlow) {
                    best = w;
                }
            } else if (w.tanks() < best.tanks() || w.tanks() == best.tanks() && w.rooms() < best.rooms()) {
                best = w;
            }
        }
        return best;
    }

    /**
     * Ends the account's life and sends Kick (ADMIN, BANNED or DUPLICATE). The account's tickets for this node that were issued
     * up to this second are void from now on, so an unused ticket or a held seat can't bring it back (D132).
     *
     * @return false if the account has no tank on this node
     */
    public boolean kick(long accountId, Codes.Kick reason) {
        kickedAt.put(accountId, clock.instant());
        Room room = accountRooms.get(accountId);
        if (room == null) {
            return false;
        }
        room.kick(accountId, reason);
        return true;
    }

    /**
     * No new reservations; the rooms close when they're empty, and when the time is over every life ends with DRAIN. A second call can
     * only shorten the time.
     *
     * @return when the drain ends
     */
    public Instant drain(int minutes) {
        Instant end = clock.instant().plus(Duration.ofMinutes(Math.max(0, minutes)));
        synchronized (roomCreation) {
            if (state == State.STOPPED) {
                return drainEndsAt == null ? clock.instant() : drainEndsAt;
            }
            if (drainEndsAt == null || end.isBefore(drainEndsAt)) {
                drainEndsAt = end;
            }
            if (state == State.OPEN) {
                state = State.DRAINING;
                log.info("Node {} drains: no new players, the rooms stop at {}", settings.getNode(), drainEndsAt);
            }
            return drainEndsAt;
        }
    }

    public void setSwitches(GameSwitches switches) {
        if (!switches.equals(this.switches)) {
            log.info("Switches: {}", switches);
        }
        this.switches = switches;
    }

    // ---------------------------------------------------------------- Hello (I/O thread)

    /** The checks of Hello (game-protocol.md §2); a taken connection goes into the room's inbox. */
    public Admission admit(Connection connection, ClientMessage.Hello hello) {
        int version = hello.getProtocolVersion();
        if (version < settings.getProtocolMinVersion() || version > Protocol.VERSION) {
            return Admission.refused(Codes.Refuse.VERSION, "protocol " + settings.getProtocolMinVersion() + " to " + Protocol.VERSION);
        }
        JoinTicket ticket;
        try {
            ticket = tickets.read(hello.getTicket(), clock.instant());
        } catch (TicketException e) {
            return Admission.refused(e.refuse(), e.getMessage());
        }
        if (ticket.getNode() != settings.getNode()) {
            return Admission.refused(Codes.Refuse.WRONG_NODE, "the ticket is for node " + ticket.getNode());
        }
        Instant kicked = kickedAt.get(ticket.getAccountId());
        // the ticket's time has whole seconds: a ticket of the kick's second is refused too, as it may be older than the kick
        if (kicked != null && !ticket.getIssuedAt().isAfter(kicked.truncatedTo(ChronoUnit.SECONDS))) {
            return Admission.refused(Codes.Refuse.TICKET_INVALID, "the ticket is older than a kick");
        }
        if (usedTickets.putIfAbsent(ticket.getId(), ticket.getExpiresAt()) != null) {
            return Admission.refused(Codes.Refuse.TICKET_USED, "the ticket was used");
        }
        if (state == State.STOPPED) {
            return Admission.refused(Codes.Refuse.SERVER_STOPPING, "the server stops");
        }
        Room room = rooms.get(ticket.getRoomId());
        if (room == null || room.isClosed()) {
            return Admission.refused(Codes.Refuse.ROOM_CLOSED, "the room is closed");
        }
        if (room.mode() != ticket.getMode()) {
            return Admission.refused(Codes.Refuse.TICKET_INVALID, "the ticket is for another mode");
        }
        long account = ticket.getAccountId();
        // set here, not by the room's worker: a second Hello within the same tick sees it and moves the first tank away
        Room other = accountRooms.put(account, room);
        if (other != null && other != room) {
            other.moveAway(account);
        }
        room.join(connection, ticket, state != State.OPEN);
        return Admission.taken(room, account);
    }

    // ---------------------------------------------------------------- the node timer, once per second

    /** Forgets old ticket ids and kicks, sends the drain notices and ends the drain. */
    public void everySecond() {
        Instant now = clock.instant();
        Instant forgetBefore = now.minus(USED_TICKET_KEEP);
        usedTickets.values().removeIf(expires -> expires.isBefore(forgetBefore));
        Instant kicksBefore = now.minus(KICK_KEEP);
        kickedAt.values().removeIf(kicked -> kicked.isBefore(kicksBefore));
        if (state != State.DRAINING) {
            return;
        }
        long left = Duration.between(now, drainEndsAt).getSeconds();
        if (left <= 0) {
            synchronized (roomCreation) {
                state = State.STOPPED;
            }
            log.info("Node {}: the drain time is over; {} rooms stop", settings.getNode(), rooms.size());
            for (Room room : rooms.values()) {
                room.stop(EndReason.DRAIN, Codes.Kick.SERVER_STOP);
            }
            return;
        }
        if (!earlyNoticeSent && left <= NOTICE_EARLY_SECONDS || !lateNoticeSent && left <= NOTICE_LATE_SECONDS) {
            earlyNoticeSent = true;
            lateNoticeSent = left <= NOTICE_LATE_SECONDS;
            for (Room room : rooms.values()) {
                room.notice((int) left);
            }
        }
    }

    // ---------------------------------------------------------------- called by the rooms (worker threads)

    GameData gameData() {
        return data;
    }

    NodeSettings settings() {
        return settings;
    }

    boolean isDraining() {
        return state != State.OPEN;
    }

    void result(LifeResult result) {
        results.accept(result);
    }

    void accountLeft(long accountId, Room room) {
        accountRooms.remove(accountId, room);
    }

    /**
     * A new tank of the account in the room: the index names the room again, as the end of the account's old tank in the same tick
     * (its 30 s ran out) may have taken the entry of this join away. False: a newer Hello for another room has the account now.
     */
    boolean accountJoined(long accountId, Room room) {
        Room now = accountRooms.putIfAbsent(accountId, room);
        return now == null || now == room;
    }

    void roomClosed(Room room) {
        rooms.remove(room.id(), room);
        accountRooms.values().removeIf(r -> r == room);
    }

    // ---------------------------------------------------------------- status

    public State state() {
        return state;
    }

    /** The modes this node can run: a game data file and the code (GameMode.isBuilt). */
    public Set<Mode> playable() {
        return playable;
    }

    /** Null when not draining. */
    public Instant drainEndsAt() {
        return drainEndsAt;
    }

    public GameSwitches switches() {
        return switches;
    }

    /** For the tests: the seeds of the next rooms. */
    void seeds(LongSupplier seeds) {
        this.seeds = seeds;
    }

    /** tanio.game.max-rooms: the lobby offers no new room on a node that has them all. */
    public int maxRooms() {
        return settings.getMaxRooms();
    }

    public int node() {
        return settings.getNode();
    }

    public int gameDataVersion() {
        return data.getVersion();
    }

    /** The rules of a mode of the game data, for the checks of the internal API. */
    public ModeRules rulesOf(Mode mode) {
        return data.mode(mode);
    }

    /** The open rooms, each as its worker saw it in the last second. */
    public List<RoomStatus> roomStatuses() {
        List<RoomStatus> list = new ArrayList<>(rooms.size());
        for (Room room : rooms.values()) {
            list.add(room.status());
        }
        list.sort((a, b) -> a.getId().compareTo(b.getId()));
        return list;
    }

    public List<WorkerStatus> workerStatuses() {
        List<WorkerStatus> list = new ArrayList<>(workers.length);
        for (RoomWorker w : workers) {
            list.add(new WorkerStatus(w.number(), w.rooms(), w.tanks(), w.roundP99Ms()));
        }
        return list;
    }

    /** Whether every worker ran a round in the last 5 s. */
    public boolean workersAlive() {
        long now = System.nanoTime();
        for (RoomWorker w : workers) {
            if (!w.isAlive(now)) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- for tests: run the workers by hand

    void roundAll() {
        for (RoomWorker w : workers) {
            w.round();
        }
    }

    Room room(String id) {
        return rooms.get(id);
    }

    Room roomOf(long accountId) {
        return accountRooms.get(accountId);
    }
}
