package io.tanio.lobby;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.lobby.game.application.GameNode;
import io.tanio.lobby.game.application.NodeApi;
import io.tanio.lobby.game.application.NodeCallException;
import io.tanio.lobby.game.application.NodeStatus;
import io.tanio.lobby.game.application.Session;
import io.tanio.lobby.game.application.Switches;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;

/** Game-servers in memory, instead of HTTP: their status, sessions and what the lobby asked them. */
@Primary
@TestComponent
public class FakeNodes implements NodeApi {

    private final Map<Integer, Node> nodes = new ConcurrentHashMap<>();
    private final ObjectMapper json = new ObjectMapper();

    /** One game-server. Tests change the fields directly. */
    public static class Node {
        public boolean down;
        public String state = "OPEN";
        public int version = 1;
        public List<String> playable = new ArrayList<>(Collections.singletonList("FFA"));
        public Switches switches = new Switches(Collections.singletonList("FFA"), true, 8);
        public final List<NodeStatus.RoomRow> rooms = new ArrayList<>();
        public double workerP99 = 2;
        public int maxRooms = 72;
        public double ioDelayMs;
        /** Not null: the node answers with this id, as a node at a wrong address would. */
        public Integer answersAs;
        public final List<Session> sessions = new ArrayList<>();
        /** The answers of the next reservations: a refusal code; when empty, the seat is held. */
        public final Deque<String> refusals = new ArrayDeque<>();
        /** "room-or-new:account" per reservation. */
        public final List<String> reservations = new ArrayList<>();
        /** The lineups of the guild match rooms that were asked for. */
        public final List<Lineup> lineups = new ArrayList<>();
        public final List<Switches> switchesSent = new ArrayList<>();
        /** "account:reason" per kick. */
        public final List<String> kicks = new ArrayList<>();
        private int roomNumbers;
        private final int id;

        Node(int id) {
            this.id = id;
        }

        /** A room with these numbers. */
        public void room(String roomId, int humans, int held, int avgLevel) {
            rooms.add(new NodeStatus.RoomRow(roomId, "FFA", humans, 3, held, avgLevel, 0.5, null));
        }

        public void session(long accountId, String roomId, boolean connected) {
            sessions.add(new Session(accountId, roomId, "FFA", connected));
        }
    }

    public Node node(int id) {
        return nodes.computeIfAbsent(id, Node::new);
    }

    public void reset() {
        nodes.clear();
    }

    @Override
    public StatusReply status(GameNode node) {
        Node n = up(node);
        int players = 0;
        int bots = 0;
        for (NodeStatus.RoomRow room : n.rooms) {
            players += room.getHumans();
            bots += room.getBots();
        }
        NodeStatus status = new NodeStatus(n.answersAs == null ? n.id : n.answersAs, n.state, n.version, players, bots, n.maxRooms,
                n.ioDelayMs, new ArrayList<>(n.playable), new ArrayList<>(n.rooms),
                Collections.singletonList(new NodeStatus.WorkerRow(1, n.rooms.size(), players + bots, n.workerP99)), n.switches);
        return new StatusReply(status, json.valueToTree(status));
    }

    @Override
    public List<Session> sessions(GameNode node) {
        return new ArrayList<>(up(node).sessions);
    }

    @Override
    public Reservation reserve(GameNode node, String mode, String roomId, List<Long> accountIds, Long withAccount) {
        Node n = up(node);
        String accounts = accountIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        n.reservations.add((roomId == null ? "new" : roomId) + ":" + accounts + (withAccount == null ? "" : " with " + withAccount));
        if (!n.refusals.isEmpty()) {
            return Reservation.refused(n.refusals.poll());
        }
        String id = roomId;
        if (id == null) {
            id = n.id + "-" + (100 + ++n.roomNumbers);
            n.room(id, 0, 1, 0);
        }
        return Reservation.held(id, Instant.now().plusSeconds(30));
    }

    @Override
    public Reservation reserve(GameNode node, String mode, Lineup lineup) {
        Node n = up(node);
        n.lineups.add(lineup);
        if (!n.refusals.isEmpty()) {
            return Reservation.refused(n.refusals.poll());
        }
        String id = n.id + "-" + (100 + ++n.roomNumbers);
        n.rooms.add(new NodeStatus.RoomRow(id, mode, 0, 0, 0, 15, 0.5, null));
        return Reservation.held(id, Instant.now().plusSeconds(30));
    }

    @Override
    public void sendSwitches(GameNode node, Switches switches) {
        Node n = up(node);
        n.switchesSent.add(switches);
        n.switches = switches;
    }

    @Override
    public boolean kick(GameNode node, long accountId, String reason) {
        Node n = up(node);
        n.kicks.add(accountId + ":" + reason);
        return n.sessions.stream().anyMatch(s -> s.getAccountId() == accountId);
    }

    private Node up(GameNode node) {
        Node n = node(node.getId());
        if (n.down) {
            throw new NodeCallException("node " + node.getId() + " is down (test)");
        }
        return n;
    }
}
