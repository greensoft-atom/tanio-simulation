package io.tanio.gameserver.room;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.Mode;
import io.tanio.game.data.Stats;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.result.LifeResult;
import io.tanio.game.ticket.JoinTicket;
import io.tanio.game.ticket.TicketCodec;
import io.tanio.gameserver.lobby.GameSwitches;
import io.tanio.gameserver.match.Lineup;
import io.tanio.gameserver.sim.SimKit;
import io.tanio.gameserver.world.Tank;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * A node with one room worker that the test runs by hand: one {@link #ticks} = 50 ms on the test clock and one tick of every room.
 * No threads, so the test may look into the rooms between ticks.
 */
public final class RoomKit {

    public static final String SECRET = "the-ticket-secret-of-the-tests-0123456789";
    public static final int NODE = 1;
    /** The seeds of the rooms come from this one, so a failed test runs the same world again. */
    public static final long SEED = 20261222L;

    public final TestClock clock = new TestClock(Instant.parse("2026-12-22T10:00:00Z"));
    public final TicketCodec codec = new TicketCodec(SECRET);
    public final List<LifeResult> results = new ArrayList<>();
    public final RoomManager manager;
    /** The mode of new rooms and reservations. */
    public Mode mode = Mode.FFA;
    private final int[] inputSeq = new int[1000];

    public RoomKit() {
        this(4);
    }

    public RoomKit(int maxRooms) {
        manager = new RoomManager(NodeSettings.builder().node(NODE).workers(1).maxRooms(maxRooms).drainMinutes(15).protocolMinVersion(1)
                .slowTickNanos(Long.MAX_VALUE).build(), SimKit.DATA, codec, clock, results::add);
        manager.seeds(new SplittableRandom(SEED)::nextLong); // the same rooms in every run
        bots(false, GameSwitches.DEFAULT_FILL_TO); // a test of rooms sees only its own players; bot tests switch them on
    }

    /** The switches bots.enabled and bots.fill-to, as the lobby sets them. */
    public void bots(boolean enabled, int fillTo) {
        Set<Mode> modes = EnumSet.of(Mode.FFA, Mode.TEAMS2, Mode.TEAMS4, Mode.TAG, Mode.MAZE, Mode.DOMINATION, Mode.GUILD_WAR,
                Mode.GUILD_CLASH);
        manager.setSwitches(new GameSwitches(modes, enabled, fillTo));
    }

    /** One round per tick, the clock 50 ms ahead each time. */
    public void ticks(int n) {
        for (int i = 0; i < n; i++) {
            clock.advance(Duration.ofMillis(1000 / Protocol.TICK_RATE));
            manager.roundAll();
        }
    }

    public void seconds(int n) {
        ticks(n * Protocol.TICK_RATE);
    }

    public Reservation reserve(String roomId, Long... accounts) {
        return reserveWith(roomId, null, accounts);
    }

    /** Joining a friend: withAccount must have a tank in the room. */
    public Reservation reserveWith(String roomId, Long withAccount, Long... accounts) {
        CompletableFuture<Reservation> answer = manager.reserve(mode, roomId, Arrays.asList(accounts), withAccount);
        if (!answer.isDone()) {
            ticks(1);
        }
        assertThat(answer).isDone();
        return answer.join();
    }

    /** A new room with seats for the accounts. */
    public Room newRoom(Long... accounts) {
        Reservation r = reserve(null, accounts);
        assertThat(r.isHeld()).as("reservation: %s", r.getProblem()).isTrue();
        return manager.room(r.getRoomId());
    }

    /** A new guild match room (D174) with the lineup, of the kit's mode. */
    public Room newGuildMatch(Lineup lineup) {
        CompletableFuture<Reservation> answer = manager.reserve(mode, null, lineup.accounts(), null, lineup);
        if (!answer.isDone()) {
            ticks(1);
        }
        Reservation r = answer.join();
        assertThat(r.isHeld()).as("reservation: %s", r.getProblem()).isTrue();
        return manager.room(r.getRoomId());
    }

    /** A room of the kit's manager, for example one that the internal API opened. */
    public Room room(String roomId) {
        return manager.room(roomId);
    }

    public JoinTicket.JoinTicketBuilder ticket(long account, Room room) {
        Instant now = clock.instant();
        return JoinTicket.builder()
                .id(UUID.randomUUID().toString())
                .accountId(account)
                .issuedAt(now)
                .expiresAt(now.plus(JoinTicket.LIFETIME))
                .node(NODE)
                .roomId(room.id())
                .mode(room.mode())
                .nickname("player" + account)
                .tag((int) (account % 10000))
                .level(10)
                .vipLevel(0)
                .stars(0)
                .bonusPct(Stats.of(0, 0, 0, 0, 0, 0, 0, 0))
                .classMask(SimKit.ALL_CLASSES)
                .look(new JoinTicket.Look("", "", ""));
    }

    public Admission hello(Connection connection, JoinTicket ticket) {
        return hello(connection, codec.sign(ticket), Protocol.VERSION);
    }

    public Admission hello(Connection connection, String token, int version) {
        return manager.admit(connection, new ClientMessage.Hello(version, token, "test"));
    }

    /** Hello with a good ticket, then one tick: the connection has its Welcome packet. */
    public FakeConnection join(long account, Room room) {
        FakeConnection connection = new FakeConnection("account " + account);
        Admission admission = hello(connection, ticket(account, room).build());
        assertThat(admission.isTaken()).as("admission: %s %s", admission.getRefuse(), admission.getText()).isTrue();
        ticks(1);
        assertThat(connection.model.welcomed).isTrue();
        return connection;
    }

    public Tank tankOf(Room room, long account) {
        for (int i = 0; i < room.world().tankIds.size(); i++) {
            Tank tank = room.world().tanks[room.world().tankIds.get(i)];
            if (tank.accountId() == account) {
                return tank;
            }
        }
        return null;
    }

    /** One Input as the client sends it every step; lastTick is the room's tick, so there is no lag. */
    public void input(Room room, Connection connection, long account, int moveX, int moveZ, int aim, boolean fire) {
        int seq = inputSeq[(int) (account % inputSeq.length)]++ & 0xFFFF;
        room.input(connection, account, new ClientMessage.Input(seq, (int) room.world().tick & 0xFFFF, moveX, moveZ, aim & 0xFFFF,
                fire ? ClientMessage.Input.FIRE : 0));
    }

    public List<LifeResult> resultsOf(long account) {
        List<LifeResult> found = new ArrayList<>();
        for (LifeResult r : results) {
            if (r.getAccountId() == account) {
                found.add(r);
            }
        }
        return found;
    }
}
