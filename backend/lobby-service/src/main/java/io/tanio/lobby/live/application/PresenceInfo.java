package io.tanio.lobby.live.application;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Value;

/** The presence of a player as its friends see it (lobby.md §7): ONLINE, AWAY, IN_GAME with mode and room, OFFLINE. */
@Value
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PresenceInfo {

    public static final String ONLINE = "ONLINE";
    public static final String AWAY = "AWAY";
    public static final String IN_GAME = "IN_GAME";
    public static final String OFFLINE = "OFFLINE";

    long accountId;
    String status;
    /** IN_GAME only. */
    String mode;
    /** IN_GAME only: friends see where a player is (D22) and can join it. */
    String roomId;

    static PresenceInfo of(long accountId, String status) {
        return new PresenceInfo(accountId, status, null, null);
    }
}
