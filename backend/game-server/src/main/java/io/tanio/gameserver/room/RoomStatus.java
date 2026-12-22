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

    @Value
    public static class Session {
        long accountId;
        /** False while the connection is lost or the player left during a fight. */
        boolean connected;
    }
}
