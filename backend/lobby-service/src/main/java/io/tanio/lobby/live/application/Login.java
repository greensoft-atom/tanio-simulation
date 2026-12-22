package io.tanio.lobby.live.application;

import java.time.Instant;
import lombok.Value;

/** What the access token of a socket says. */
@Value
public class Login {
    long accountId;
    /** The session id (claim sid) of identity-service. */
    String sessionId;
    Instant expiresAt;
}
