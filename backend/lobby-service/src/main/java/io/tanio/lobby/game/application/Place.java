package io.tanio.lobby.game.application;

import java.time.Instant;
import lombok.Value;

/** Where an account has a tank, or will have one: a row of {@link InGameDirectory}. */
@Value
public class Place {

    long accountId;
    int node;
    String roomId;
    String mode;
    /** True: the lobby signed a ticket for this room, and the node doesn't list the account (yet, or any more). */
    boolean ticket;
    /** False while the connection is lost and the tank waits (and for a ticket). */
    boolean connected;
    /** When the lobby first saw the account in this room, or signed the ticket. */
    Instant since;
    /**
     * When the lobby last signed a ticket for this room; null if it didn't since the account is in the room. While that ticket is
     * valid, the account stays in the room as a ticket place when its tank leaves (D132).
     */
    Instant ticketAt;

    static Place ticket(long accountId, int node, String roomId, String mode, Instant at) {
        return new Place(accountId, node, roomId, mode, true, false, at, at);
    }

    /** The tank left the room, but the newest ticket for it may still be used. */
    Place asTicket() {
        return ticket(accountId, node, roomId, mode, ticketAt);
    }

    Place withTicketAt(Instant at) {
        return new Place(accountId, node, roomId, mode, ticket, connected, since, at);
    }

    public boolean isIn(int otherNode, String otherRoom) {
        return node == otherNode && roomId.equals(otherRoom);
    }
}
