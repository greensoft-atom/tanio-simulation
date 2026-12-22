package io.tanio.lobby.live.application;

import java.time.Instant;
import lombok.Value;

/** One open socket, for the admin page. */
@Value
public class SocketInfo {
    long accountId;
    Instant connectedAt;
    String ip;
    String clientVersion;
    int gameDataVersion;
    Instant lastHeardAt;
    PresenceInfo presence;
}
