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
    /** True: the lobby signed a ticket for this room, and the node doesn't list the account yet. */
    boolean ticket;
    /** False while the connection is lost and the tank waits (and for a ticket). */
    boolean connected;
    /** When the lobby first saw the account in this room, or signed the ticket. */
    Instant since;

    boolean isIn(int otherNode, String otherRoom) {
        return node == otherNode && roomId.equals(otherRoom);
    }
}
