package io.tanio.lobby.game.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.game.data.RuleSet;
import java.time.Instant;
import java.util.Collections;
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
    default Reservation reserve(GameNode node, String mode, String roomId, long accountId) {
        return reserve(node, mode, roomId, Collections.singletonList(accountId), null);
    }

    /**
     * Holds a seat for 30 s for each account (a party: one room for all); without a room id in a new room.
     *
     * @param withAccount joining a friend: the friend must have a tank in the room, else FRIEND_GONE; null otherwise
     */
    Reservation reserve(GameNode node, String mode, String roomId, List<Long> accountIds, Long withAccount);

    /** A new room of a guild mode for a guild match (D174): only the accounts of the lineup enter it, each on its side. */
    Reservation reserve(GameNode node, String mode, Lineup lineup);

    void sendSwitches(GameNode node, Switches switches);

    /** @return false if the account has no tank on the node */
    boolean kick(GameNode node, long accountId, String reason);

    /** GET /internal/status: read for the lobby, and as it came for the admin. */
    @Value
    class StatusReply {
        NodeStatus status;
        JsonNode raw;
    }

    /** The lineup of a guild match room: the rule set (D183) and the sides in team order. */
    @Value
    class Lineup {
        long guildMatchId;
        boolean friendly;
        RuleSet ruleSet;
        List<Side> sides;
    }

    /** One side: its team (1 Blue, 2 Red, ...), its guild and its starters. */
    @Value
    class Side {
        int team;
        long guildId;
        List<Long> accountIds;
    }

    /** The answer to a reservation: a seat, or the reason why not. */
    @Value
    class Reservation {
        /** Null if refused. */
        String roomId;
        Instant expiresAt;
        /**
         * ROOM_FULL, ROOM_GONE, NODE_DRAINING, ROOM_LIMIT, MODE_CLOSED, FRIEND_GONE, NOT_LISTED (a guild match room) or ROOM_BUSY;
         * NODE_FAILED; null if held.
         */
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
