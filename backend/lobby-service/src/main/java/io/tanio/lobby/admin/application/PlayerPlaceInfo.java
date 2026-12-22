package io.tanio.lobby.admin.application;

import java.time.Instant;
import lombok.Value;

/** Where a player is: in a game (node, room) or not. */
@Value
public class PlayerPlaceInfo {
    long accountId;
    boolean inGame;
    /** True: a ticket was signed in the last 40 s, and the node doesn't list the player yet. */
    boolean joining;
    Integer node;
    String roomId;
    String mode;
    Boolean connected;
    Instant since;
}
