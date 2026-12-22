package io.tanio.lobby.game.application;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.List;
import lombok.Value;

/**
 * The internal API of the game-servers (realtime-and-rooms.md §10). Every method throws {@link NodeCallException} when the node
 * doesn't answer in time or answers with something unexpected.
 */
public interface NodeApi {

    StatusReply status(GameNode node);

    List<Session> sessions(GameNode node);

    /** Holds a seat for 30 s; without a room id in a new room. */
    Reservation reserve(GameNode node, String mode, String roomId, long accountId);

    void sendSwitches(GameNode node, Switches switches);

    /** @return false if the account has no tank on the node */
    boolean kick(GameNode node, long accountId, String reason);

    /** GET /internal/status: read for the lobby, and as it came for the admin. */
    @Value
    class StatusReply {
        NodeStatus status;
        JsonNode raw;
    }

    /** The answer to a reservation: a seat, or the reason why not. */
    @Value
    class Reservation {
        /** Null if refused. */
        String roomId;
        Instant expiresAt;
        /** ROOM_FULL, ROOM_GONE, NODE_DRAINING, ROOM_LIMIT, MODE_CLOSED or ROOM_BUSY; null if held. */
        String refusal;

        public static Reservation held(String roomId, Instant expiresAt) {
            return new Reservation(roomId, expiresAt, null);
        }

        public static Reservation refused(String code) {
            return new Reservation(null, null, code);
        }

        public boolean isHeld() {
            return refusal == null;
        }
    }
}
