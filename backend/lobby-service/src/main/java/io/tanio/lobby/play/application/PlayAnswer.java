package io.tanio.lobby.play.application;

import java.time.Instant;
import lombok.Value;

/** The answer of POST /play (lobby.md §4.1). The client opens its server address + wsPath and sends Hello with the ticket. */
@Value
public class PlayAnswer {
    /** The mode of the room: the requested one, or the one of the room where the account's tank still is. */
    String mode;
    String wsPath;
    String ticket;
    Instant expiresAt;
}
