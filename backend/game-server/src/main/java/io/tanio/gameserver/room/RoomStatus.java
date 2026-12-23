package io.tanio.gameserver.room;

import java.util.List;
import lombok.Value;

/** A room's numbers for GET /internal/status and /internal/sessions, made by its worker once per second (realtime-and-rooms.md §10). */
@Value
public class RoomStatus {
    String id;
    String mode;
    int humans;
    int bots;
    /** Seats held by reservations that weren't used yet. */
    int held;
    int avgLevel;
    double tickP99Ms;
    /** One row per human tank. */
    List<Session> sessions;
    /** Per team, in the order of the team ids; empty in modes without teams. */
    List<TeamCount> teams;
    /** The match of a match room (Domination, D171); null in endless modes, and then not in the JSON. */
    MatchState match;

    @Value
    public static class MatchState {
        /** WAITING, RUNNING or INTERMISSION; a guild match room also WARMUP and OVERTIME (D174) */
        String phase;
        /** RUNNING: to the time limit; OVERTIME: to its end; WARMUP: to the match; INTERMISSION: to the next match; WAITING: 0 */
        int secondsLeft;
        /** The running or the last match (its id in ranking), null before the first */
        String matchId;
        /** The winner of the last match: 0 for a draw, no winner or no match yet */
        int lastWinner;
    }

    @Value
    public static class TeamCount {
        int team;
        int humans;
        int bots;
        int held;
    }

    @Value
    public static class Session {
        long accountId;
        /** False while the connection is lost or the player left during a fight. */
        boolean connected;
    }
}
