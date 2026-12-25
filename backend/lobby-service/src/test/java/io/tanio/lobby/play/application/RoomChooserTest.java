package io.tanio.lobby.play.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.lobby.game.application.GameNode;
import io.tanio.lobby.game.application.NodeStatus;
import io.tanio.lobby.game.application.NodeView;
import io.tanio.lobby.game.application.Switches;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Step 3 of /play: which rooms and nodes are asked, in which order (lobby.md §4.1). */
class RoomChooserTest {

    private static final Instant NOW = Instant.parse("2026-12-22T12:00:00Z");
    private static final int CAP = 18;
    private final RecentHolds holds = new RecentHolds();

    @Test
    void fewHumansFullestFirstThenTheNearestLevelThenNewRooms() {
        NodeView one = node(1, "OPEN", 1, 2.0, room("1-1", 3, 0, 10), room("1-2", 9, 1, 50), room("1-3", 14, 0, 40),
                room("1-4", 13, 0, 25), room("1-5", 18, 0, 30), roomOf("TEAMS2", "1-6", 1));
        NodeView two = node(2, "OPEN", 1, 2.0, room("2-1", 10, 0, 90));
        assertThat(targets(choose(Arrays.asList(one, two), 30)))
                .containsExactly("1/1-2", "2/2-1", "1/1-1", "1/1-4", "1/1-3", "2/new", "1/new");
    }

    @Test
    void recentHoldsCountUntilTheStatusShowsThem() {
        NodeView one = node(1, "OPEN", 1, 2.0, room("1-1", 17, 0, 10));
        NodeView two = node(2, "OPEN", 1, 2.0);
        holds.add(1, "1-1", NOW.minusSeconds(1));
        holds.add(2, "2-9", NOW.minusSeconds(1));
        holds.add(2, "2-9", NOW.minusSeconds(1));
        assertThat(targets(choose(Arrays.asList(one, two), 10))).as("17 + 1 is full; node 1 has 18 players, node 2 has 2").containsExactly("2/new", "1/new");
        assertThat(targets(RoomChooser.choose(Arrays.asList(one, two), "FFA", CAP, 0, 1, 1, 10, holds, NOW.plusSeconds(2), 0)))
                .as("after 3 s").containsExactly("1/1-1", "2/new", "1/new");
    }

    @Test
    void onlyNodesThatAreUpOpenFastAndRunTheMode() {
        NodeView draining = node(1, "DRAINING", 1, 2.0, room("1-1", 5, 0, 10));
        NodeView slow = node(2, "OPEN", 1, 41.0, room("2-1", 5, 0, 10));
        NodeView noFfa = node(3, "OPEN", 1, 2.0);
        noFfa = new NodeView(noFfa.getNode(), true, 0, NOW, status(3, "OPEN", 1, 2.0, Collections.singletonList("TEAMS2")), null);
        NodeView down = new NodeView(node(4, "OPEN", 1, 2.0).getNode(), false, 3, NOW, node(4, "OPEN", 1, 2.0).getStatus(), null);
        NodeView good = node(5, "OPEN", 1, 40.0);
        NodeView ioBehind = node(6, "OPEN", 1, 2.0, 72, 201.0, room("6-1", 5, 0, 10));
        NodeView ioJustInTime = node(7, "OPEN", 1, 2.0, 72, 200.0);
        assertThat(targets(choose(Arrays.asList(draining, slow, noFfa, down, good, ioBehind, ioJustInTime), 10)))
                .as("node 6: its players get packets 201 ms late").containsExactly("5/new", "7/new");
    }

    @Test
    void noNodeOrTheWrongGameData() {
        NodeView down = new NodeView(new GameNode(1, "http://x"), false, 0, null, null, null);
        assertThat(choose(Collections.singletonList(down), 10).getProblem()).isEqualTo(RoomChooser.Problem.NO_NODE);
        NodeView old = node(2, "OPEN", 2, 2.0);
        assertThat(choose(Arrays.asList(down, old), 10).getProblem()).isEqualTo(RoomChooser.Problem.GAME_DATA_MISMATCH);
        NodeView full = node(3, "DRAINING", 1, 2.0);
        RoomChooser.Choice none = choose(Arrays.asList(old, full), 10);
        assertThat(none.getProblem()).as("the version fits, but the node is draining").isNull();
        assertThat(none.getTargets()).isEmpty();
    }

    @Test
    void aNodeWithAllItsRoomsOpensNoNewOne() {
        NodeView full = node(1, 2, room("1-1", 18, 0, 10), room("1-2", 18, 0, 10));
        NodeView space = node(2, 2, room("2-1", 18, 0, 10));
        NodeView older = node(3, 0, room("3-1", 18, 0, 10), room("3-2", 18, 0, 10));
        assertThat(targets(choose(Arrays.asList(full, space), 10))).containsExactly("2/new");
        assertThat(targets(choose(Collections.singletonList(full), 10))).as("every seat taken, no room left: no target").isEmpty();
        assertThat(targets(choose(Collections.singletonList(older), 10))).as("a node that doesn't say may open one").containsExactly("3/new");
    }

    @Test
    void aPartyGoesOnlyToARoomWhereOneTeamHasItsSeatsBelowTheTeamCap() {
        NodeStatus.RoomRow tight = teamsRoom("1-1", 8, 6);
        NodeStatus.RoomRow roomy = teamsRoom("1-2", 8, 5);
        NodeStatus status = new NodeStatus(1, "OPEN", 1, 27, 0, 72, 0, Arrays.asList("FFA", "TEAMS2"), Arrays.asList(tight, roomy),
                Collections.singletonList(new NodeStatus.WorkerRow(1, 2, 0, 2.0)), switches());
        NodeView node = new NodeView(new GameNode(1, "http://node-1"), true, 0, NOW, status, null);

        assertThat(targets(RoomChooser.choose(Collections.singletonList(node), "TEAMS2", CAP, 9, 4, 1, 10, holds, NOW, 0)))
                .as("14 + 4 fits the room, but no team of 1-1 has 4 seats below 9").containsExactly("1/1-2", "1/new");
        assertThat(targets(RoomChooser.choose(Collections.singletonList(node), "TEAMS2", CAP, 9, 1, 1, 10, holds, NOW, 0)))
                .containsExactly("1/1-1", "1/1-2", "1/new");
    }

    /** 4 Teams (D162): the room's cap is 20 (4 × 5), and a party of k needs one team with k seats below 5. */
    @Test
    void inFourTeamsAPartyGoesOnlyToARoomWhereOneTeamHasItsSeatsBelowFive() {
        NodeStatus.RoomRow even = fourTeamsRoom("1-1", 4, 4, 4, 4);
        NodeStatus.RoomRow purpleHasTwo = fourTeamsRoom("1-2", 5, 5, 5, 3);
        NodeStatus status = new NodeStatus(1, "OPEN", 1, 34, 0, 72, 0, Arrays.asList("FFA", "TEAMS2", "TEAMS4"),
                Arrays.asList(even, purpleHasTwo), Collections.singletonList(new NodeStatus.WorkerRow(1, 2, 0, 2.0)), switches());
        NodeView node = new NodeView(new GameNode(1, "http://node-1"), true, 0, NOW, status, null);

        assertThat(targets(RoomChooser.choose(Collections.singletonList(node), "TEAMS4", 20, 5, 2, 1, 10, holds, NOW, 0)))
                .as("16 + 2 fits 1-1, but every team there would have 6").containsExactly("1/1-2", "1/new");
        assertThat(targets(RoomChooser.choose(Collections.singletonList(node), "TEAMS4", 20, 5, 3, 1, 10, holds, NOW, 0)))
                .as("1-1: no team has 3 seats below 5; 1-2: 18 + 3 is above 20").containsExactly("1/new");
        assertThat(targets(RoomChooser.choose(Collections.singletonList(node), "TEAMS4", 20, 5, 1, 1, 10, holds, NOW, 0)))
                .as("one seat fits both rooms").containsExactlyInAnyOrder("1/1-1", "1/1-2", "1/new");
    }

    /** The room reserve (D188): while the Guild War nodes have no more free rooms than it, only a tournament game opens one there. */
    @Test
    void theRoomReserveKeepsTheLastFreeRoomsOfTheGuildWarNodesForTournamentGames() {
        NodeView war = guildWarNode(1, 4, room("1-1", 18, 0, 10), room("1-2", 5, 0, 10));
        NodeView ffaOnly = node(2, 72);
        List<NodeView> both = Arrays.asList(war, ffaOnly);
        assertThat(RoomChooser.freeGuildRooms(both, holds, NOW, 1)).as("4 rooms, 2 open; node 2 doesn't play Guild War").isEqualTo(2);

        RoomChooser.Choice held = RoomChooser.choose(both, "FFA", CAP, 0, 1, 1, 10, holds, NOW, 2);
        assertThat(targets(held)).as("the rooms with seats stay; a node without Guild War opens rooms").containsExactly("1/1-2", "2/new");
        assertThat(held.isHeldBack()).isTrue();
        RoomChooser.Choice free = RoomChooser.choose(both, "FFA", CAP, 0, 1, 1, 10, holds, NOW, 1);
        assertThat(targets(free)).as("2 free, 1 held").containsExactly("1/1-2", "2/new", "1/new");
        assertThat(free.isHeldBack()).isFalse();
        RoomChooser.Choice game = RoomChooser.choose(Collections.singletonList(war), "GUILD_WAR", 10, 0, 10, 1, 0, holds, NOW, 0);
        assertThat(targets(game)).as("a tournament game takes a held room").containsExactly("1/new");

        holds.add(1, "1-3", NOW.minusSeconds(1));
        assertThat(RoomChooser.freeGuildRooms(both, holds, NOW, 1)).as("a room opened a second ago, not in the status yet").isEqualTo(1);
        assertThat(targets(RoomChooser.choose(both, "FFA", CAP, 0, 1, 1, 10, holds, NOW, 1))).containsExactly("1/1-2", "2/new");
        holds.add(1, "1-2", NOW.minusSeconds(1));
        assertThat(RoomChooser.freeGuildRooms(both, holds, NOW, 1)).as("a seat in a listed room is no new room").isEqualTo(1);
        assertThat(RoomChooser.freeGuildRooms(both, holds, NOW.plusSeconds(3), 1)).as("after 3 s the status shows it").isEqualTo(2);

        NodeView older = guildWarNode(3, 0);
        assertThat(RoomChooser.freeGuildRooms(Arrays.asList(war, older), holds, NOW.plusSeconds(3), 1))
                .as("a node that doesn't say its limit: no limit known").isEqualTo(Integer.MAX_VALUE);
        NodeView draining = new NodeView(war.getNode(), true, 0, NOW, new NodeStatus(1, "DRAINING", 1, 23, 0, 4, 0,
                war.getStatus().getPlayable(), war.getStatus().getRooms(), war.getStatus().getWorkers(), switches()), null);
        assertThat(RoomChooser.freeGuildRooms(Collections.singletonList(draining), holds, NOW.plusSeconds(3), null))
                .as("a draining node opens no room for anybody").isZero();

        NodeStatus newer = new NodeStatus(4, "OPEN", 2, 18, 0, 1, 0, Arrays.asList("FFA", "GUILD_WAR"),
                Collections.singletonList(room("4-1", 18, 0, 10)), war.getStatus().getWorkers(), switches());
        List<NodeView> release = Arrays.asList(war, new NodeView(new GameNode(4, "http://node-4"), true, 0, NOW, newer, null));
        assertThat(RoomChooser.freeGuildRooms(release, holds, NOW.plusSeconds(3), 1)).as("version 1: node 1").isEqualTo(2);
        assertThat(RoomChooser.freeGuildRooms(release, holds, NOW.plusSeconds(3), 2)).as("version 2: node 4 is full").isZero();
        assertThat(RoomChooser.freeGuildRooms(release, holds, NOW.plusSeconds(3), null)).as("the fewest of both").isZero();
        assertThat(RoomChooser.choose(release, "FFA", CAP, 0, 1, 1, 10, holds, NOW.plusSeconds(3), 1).isHeldBack())
                .as("version 1 has its reserve").isFalse();
    }

    private RoomChooser.Choice choose(List<NodeView> nodes, int level) {
        return RoomChooser.choose(nodes, "FFA", CAP, 0, 1, 1, level, holds, NOW, 0);
    }

    private static List<String> targets(RoomChooser.Choice choice) {
        assertThat(choice.getProblem()).isNull();
        return choice.getTargets().stream()
                .map(t -> t.getNode().getId() + "/" + (t.getRoomId() == null ? "new" : t.getRoomId()))
                .collect(Collectors.toList());
    }

    private static NodeView node(int id, String state, int version, double workerMs, NodeStatus.RoomRow... rooms) {
        return node(id, state, version, workerMs, 72, rooms);
    }

    private static NodeView node(int id, int maxRooms, NodeStatus.RoomRow... rooms) {
        return node(id, "OPEN", 1, 2.0, maxRooms, rooms);
    }

    private static NodeView node(int id, String state, int version, double workerMs, int maxRooms, NodeStatus.RoomRow... rooms) {
        return node(id, state, version, workerMs, maxRooms, 0, rooms);
    }

    private static NodeView node(int id, String state, int version, double workerMs, int maxRooms, double ioDelayMs,
            NodeStatus.RoomRow... rooms) {
        NodeStatus status = new NodeStatus(id, state, version, sum(rooms), 0, maxRooms, ioDelayMs, Collections.singletonList("FFA"),
                Arrays.asList(rooms), Collections.singletonList(new NodeStatus.WorkerRow(1, rooms.length, 0, workerMs)), switches());
        return new NodeView(new GameNode(id, "http://node-" + id), true, 0, NOW, status, null);
    }

    private static NodeView guildWarNode(int id, int maxRooms, NodeStatus.RoomRow... rooms) {
        NodeStatus status = new NodeStatus(id, "OPEN", 1, sum(rooms), 0, maxRooms, 0, Arrays.asList("FFA", "GUILD_WAR"),
                Arrays.asList(rooms), Collections.singletonList(new NodeStatus.WorkerRow(1, rooms.length, 0, 2.0)), switches());
        return new NodeView(new GameNode(id, "http://node-" + id), true, 0, NOW, status, null);
    }

    private static NodeStatus status(int id, String state, int version, double workerMs, List<String> playable) {
        return new NodeStatus(id, state, version, 0, 0, 72, 0, playable, new ArrayList<>(),
                Collections.singletonList(new NodeStatus.WorkerRow(1, 0, 0, workerMs)), switches());
    }

    private static Switches switches() {
        return new Switches(Collections.singletonList("FFA"), true, 8);
    }

    private static int sum(NodeStatus.RoomRow... rooms) {
        int humans = 0;
        for (NodeStatus.RoomRow r : rooms) {
            humans += r.getHumans();
        }
        return humans;
    }

    private static NodeStatus.RoomRow room(String id, int humans, int held, int avgLevel) {
        return new NodeStatus.RoomRow(id, "FFA", humans, 0, held, avgLevel, 1.0, null);
    }

    private static NodeStatus.RoomRow roomOf(String mode, String id, int humans) {
        return new NodeStatus.RoomRow(id, mode, humans, 0, 0, 10, 1.0, null);
    }

    private static NodeStatus.RoomRow fourTeamsRoom(String id, int blue, int red, int green, int purple) {
        return new NodeStatus.RoomRow(id, "TEAMS4", blue + red + green + purple, 0, 0, 10, 1.0,
                Arrays.asList(new NodeStatus.TeamRow(1, blue, 0, 0), new NodeStatus.TeamRow(2, red, 0, 0),
                        new NodeStatus.TeamRow(3, green, 0, 0), new NodeStatus.TeamRow(4, purple, 0, 0)));
    }

    private static NodeStatus.RoomRow teamsRoom(String id, int blue, int red) {
        return new NodeStatus.RoomRow(id, "TEAMS2", blue + red, 0, 0, 10, 1.0,
                Arrays.asList(new NodeStatus.TeamRow(1, blue, 0, 0), new NodeStatus.TeamRow(2, red, 0, 0)));
    }
}
