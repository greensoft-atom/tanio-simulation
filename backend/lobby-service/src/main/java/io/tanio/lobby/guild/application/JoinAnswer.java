package io.tanio.lobby.guild.application;

import lombok.Value;

/** POST /social/guilds/{id}/join-requests: joined at once (OPEN), or a request is open (REQUEST). */
@Value
public class JoinAnswer {
    boolean joined;
    /** Null if joined. */
    Long requestId;
    GuildCard guild;
}
