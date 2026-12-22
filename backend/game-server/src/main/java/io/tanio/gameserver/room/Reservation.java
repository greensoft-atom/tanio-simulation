package io.tanio.gameserver.room;

import java.time.Instant;
import lombok.Value;

/** The answer to POST /internal/reservations: a room and how long its seats are held, or why not (realtime-and-rooms.md §10). */
@Value
public class Reservation {

    public enum Problem {
        /** The room has no free seat for all of the accounts. */
        ROOM_FULL,
        /** The room is closed. */
        ROOM_GONE,
        NODE_DRAINING,
        /** The node has max-rooms rooms. */
        ROOM_LIMIT,
        /** The mode is switched off, or has no game data. */
        MODE_CLOSED,
        /** Joining a friend (withAccount): the friend has no tank in this room any more. */
        FRIEND_GONE
    }

    String roomId;
    Instant expiresAt;
    Problem problem;

    static Reservation held(String roomId, Instant expiresAt) {
        return new Reservation(roomId, expiresAt, null);
    }

    static Reservation refused(Problem problem) {
        return new Reservation(null, null, problem);
    }

    public boolean isHeld() {
        return problem == null;
    }
}
