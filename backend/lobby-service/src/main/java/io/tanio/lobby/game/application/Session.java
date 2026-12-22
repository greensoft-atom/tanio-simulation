package io.tanio.lobby.game.application;

import lombok.Value;

/** An account with a tank on a game-server: one row of GET /internal/sessions. */
@Value
public class Session {
    long accountId;
    String roomId;
    String mode;
    /** False while the connection is lost and the tank waits for it. */
    boolean connected;
}
