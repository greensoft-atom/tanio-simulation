package io.tanio.lobby.game.application;

import java.util.Collections;
import java.util.List;
import lombok.Value;

/**
 * The part of GET /internal/status of a game-server that the lobby uses (realtime-and-rooms.md §10). Fields that a newer
 * game-server adds are ignored here; the admin sees the whole answer.
 */
@Value
public class NodeStatus {

    public static final String OPEN = "OPEN";

    int node;
    /** OPEN, DRAINING or STOPPED. */
    String state;
    int gameDataVersion;
    /** Humans with a tank on the node. */
    int players;
    int bots;
    /** The most rooms the node opens; 0: a game-server older than D135 that doesn't say. */
    int maxRooms;
    /** How far the node's I/O threads are behind, in ms: its players get packets this much late (0 from an older node, D135). */
    double ioDelayMs;
    /** The modes the node can run. */
    List<String> playable;
    List<RoomRow> rooms;
    List<WorkerRow> workers;
    Switches switches;

    public boolean isOpen() {
        return OPEN.equals(state);
    }

    /** Whether a reservation for a new room may succeed: the node hasn't opened all its rooms (as it said a second ago). */
    public boolean canOpenRoom() {
        return maxRooms == 0 || getRooms().size() < maxRooms;
    }

    public boolean canPlay(String mode) {
        return playable != null && playable.contains(mode);
    }

    public List<RoomRow> getRooms() {
        return rooms == null ? Collections.<RoomRow>emptyList() : rooms;
    }

    public List<WorkerRow> getWorkers() {
        return workers == null ? Collections.<WorkerRow>emptyList() : workers;
    }

    /** One room, as its worker saw it in the last second. */
    @Value
    public static class RoomRow {
        String id;
        String mode;
        int humans;
        int bots;
        /** Seats held by reservations that weren't used yet. */
        int held;
        /** The average player level of the humans; 0 without humans. */
        int avgLevel;
        double tickP99Ms;
        /** Per team of a team mode (2 Teams, 4 Teams); null without teams, and from a game-server older than D150. */
        List<TeamRow> teams;

        /** Whether one team has `seats` free seats below `cap` (the soft cap of a team): a party is never split (D142). */
        public boolean teamHasRoom(int seats, int cap) {
            if (teams == null || teams.isEmpty()) {
                return true;
            }
            for (TeamRow team : teams) {
                if (team.getHumans() + team.getHeld() + seats <= cap) {
                    return true;
                }
            }
            return false;
        }
    }

    /** One team of a room: humans with a tank, bots, and seats held for humans. */
    @Value
    public static class TeamRow {
        int team;
        int humans;
        int bots;
        int held;
    }

    /** One room worker: a thread that runs the ticks of its rooms. */
    @Value
    public static class WorkerRow {
        int number;
        int rooms;
        int tanks;
        /** p99 of one round over all its rooms, in ms. */
        double tickP99Ms;
    }
}
