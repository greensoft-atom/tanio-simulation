package io.tanio.lobby.play.application;

import io.tanio.game.data.Mode;
import io.tanio.lobby.game.application.GameNode;
import io.tanio.lobby.game.application.NodeStatus;
import io.tanio.lobby.game.application.NodeView;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Value;

/**
 * Step 3 of /play (lobby.md §4, D44, D131): the rooms that may take one more player, best first, then a new room on the nodes with
 * the fewest players. Only nodes that are up and open, that have the client's game data and can run the mode, that have a
 * worker below 40 ms and whose I/O is at most 200 ms behind. While the free rooms of the nodes that play Guild War are no more
 * than the room reserve for tournament games (D188), only those games open a new room there. Plain logic: it reads only what it
 * gets.
 */
final class RoomChooser {

    /** Rooms with fewer humans are filled first, the fullest first; above it the nearest average level wins. */
    static final int FILL_FIRST_BELOW = 12;
    /** A node whose workers are all slower gets no new players: its rooms already run late. */
    static final double SLOW_WORKER_MS = 40;
    /** A node whose I/O threads are further behind gets no new players: its players already get old packets (D135). */
    static final double SLOW_IO_MS = 200;
    /** The mode of tournament games: the room reserve is counted on the nodes that play it. */
    private static final String GUILD_WAR = Mode.GUILD_WAR.name();

    enum Problem {
        /** No node is up. */
        NO_NODE,
        /** Nodes are up, but none has the client's game data: the client must update, or the server is being updated. */
        GAME_DATA_MISMATCH
    }

    /** A room to reserve in; roomId null = a new room on the node. */
    @Value
    static class Target {
        GameNode node;
        String roomId;
    }

    /**
     * Either a problem or the targets, best first (maybe none: every room is full and no node may open one); heldBack: new rooms
     * were left out for the room reserve.
     */
    @Value
    static class Choice {
        Problem problem;
        List<Target> targets;
        boolean heldBack;
    }

    private RoomChooser() {
    }

    /**
     * @param cap     the most humans the lobby puts into a room: the soft cap of the mode (FFA 18 of 20 seats)
     * @param teamCap the soft cap of one team in a team mode (2 Teams: 9 of 10 seats), 0 without teams: all seats of a party must
     *                fit into one team, so a room where no team has them is skipped (the game-server would refuse it)
     * @param seats   how many seats are needed in one room: 1, or the size of a party
     * @param reserve the rooms to keep free for tournament games on the nodes that play Guild War: 0 for such a game itself
     */
    static Choice choose(List<NodeView> nodes, String mode, int cap, int teamCap, int seats, int gameDataVersion, int level,
            RecentHolds holds, Instant now, int reserve) {
        boolean anyUp = false;
        boolean anyVersion = false;
        List<NodeView> usable = new ArrayList<>();
        for (NodeView view : nodes) {
            NodeStatus status = view.getStatus();
            if (!view.isUp() || status == null) {
                continue;
            }
            anyUp = true;
            if (status.getGameDataVersion() != gameDataVersion) {
                continue;
            }
            anyVersion = true;
            if (status.isOpen() && status.canPlay(mode) && hasFastWorker(status) && status.getIoDelayMs() <= SLOW_IO_MS) {
                usable.add(view);
            }
        }
        if (!anyUp) {
            return new Choice(Problem.NO_NODE, new ArrayList<>(), false);
        }
        if (!anyVersion) {
            return new Choice(Problem.GAME_DATA_MISMATCH, new ArrayList<>(), false);
        }

        List<Candidate> rooms = new ArrayList<>();
        for (NodeView view : usable) {
            for (NodeStatus.RoomRow room : view.getStatus().getRooms()) {
                if (!mode.equals(room.getMode())) {
                    continue;
                }
                int taken = room.getHumans() + room.getHeld() + holds.count(view.getNode().getId(), room.getId(), now);
                if (taken + seats <= cap && (teamCap == 0 || room.teamHasRoom(seats, teamCap))) {
                    rooms.add(new Candidate(view.getNode(), room, taken, Math.abs(room.getAvgLevel() - level)));
                }
            }
        }
        rooms.sort(Comparator.comparing((Candidate c) -> c.taken >= FILL_FIRST_BELOW)
                .thenComparing(c -> c.taken < FILL_FIRST_BELOW ? -c.taken : c.levelGap)
                .thenComparing(c -> c.node.getId())
                .thenComparing(c -> c.room.getId()));

        List<Target> targets = new ArrayList<>();
        for (Candidate c : rooms) {
            targets.add(new Target(c.node, c.room.getId()));
        }
        usable.sort(Comparator.comparing((NodeView v) -> v.getStatus().getPlayers() + holds.countOnNode(v.getNode().getId(), now))
                .thenComparing(v -> v.getStatus().getRooms().size())
                .thenComparing(v -> v.getNode().getId()));
        boolean holdBack = reserve > 0 && freeGuildRooms(nodes, holds, now, gameDataVersion) <= reserve;
        boolean heldBack = false;
        for (NodeView view : usable) {
            if (view.getStatus().canOpenRoom()) {
                if (holdBack && servesTournaments(view)) {
                    heldBack = true;
                } else {
                    targets.add(new Target(view.getNode(), null));
                }
            }
        }
        return new Choice(null, targets, heldBack);
    }

    /**
     * The rooms that the nodes playing Guild War may still open (D188): their max-rooms minus the rooms in their status and the
     * rooms this lobby opened in the last 3 s that the status doesn't show yet. Only the nodes of the game data version, as a room is
     * opened only for its version; without a version the fewest of any version (0 without such nodes). A node that doesn't say its
     * max-rooms (older than D135) has no known limit: then {@link Integer#MAX_VALUE}.
     */
    static int freeGuildRooms(List<NodeView> nodes, RecentHolds holds, Instant now, Integer gameDataVersion) {
        Map<Integer, Long> free = new HashMap<>();
        for (NodeView view : nodes) {
            if (!servesTournaments(view)) {
                continue;
            }
            NodeStatus status = view.getStatus();
            if (gameDataVersion != null && status.getGameDataVersion() != gameDataVersion) {
                continue;
            }
            Set<String> listed = new HashSet<>();
            for (NodeStatus.RoomRow room : status.getRooms()) {
                listed.add(room.getId());
            }
            long rooms = status.getMaxRooms() == 0 ? Integer.MAX_VALUE
                    : Math.max(0, status.getMaxRooms() - listed.size() - holds.newRooms(view.getNode().getId(), listed, now));
            free.merge(status.getGameDataVersion(), rooms, Long::sum);
        }
        long fewest = free.isEmpty() ? 0 : Collections.min(free.values());
        return (int) Math.min(fewest, Integer.MAX_VALUE);
    }

    /** A node where a tournament game may open its room: up, open, playing Guild War, a fast worker and its I/O in time. */
    private static boolean servesTournaments(NodeView view) {
        NodeStatus status = view.getStatus();
        return view.isUp() && status != null && status.isOpen() && status.canPlay(GUILD_WAR) && hasFastWorker(status)
                && status.getIoDelayMs() <= SLOW_IO_MS;
    }

    private static boolean hasFastWorker(NodeStatus status) {
        if (status.getWorkers().isEmpty()) {
            return true;
        }
        for (NodeStatus.WorkerRow worker : status.getWorkers()) {
            if (worker.getTickP99Ms() <= SLOW_WORKER_MS) {
                return true;
            }
        }
        return false;
    }

    private static final class Candidate {
        final GameNode node;
        final NodeStatus.RoomRow room;
        final int taken;
        final int levelGap;

        Candidate(GameNode node, NodeStatus.RoomRow room, int taken, int levelGap) {
            this.node = node;
            this.room = room;
            this.taken = taken;
            this.levelGap = levelGap;
        }
    }
}
