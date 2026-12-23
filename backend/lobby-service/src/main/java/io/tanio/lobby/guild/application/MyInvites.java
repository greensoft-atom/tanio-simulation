package io.tanio.lobby.guild.application;

import io.tanio.lobby.social.application.CardInfo;
import java.time.Instant;
import java.util.List;
import lombok.Value;

/** GET /social/guild-invites: the open invites to me and my open join requests, newest first. */
@Value
public class MyInvites {

    List<Invite> invites;
    List<Request> requests;

    @Value
    public static class Invite {
        long inviteId;
        GuildCard guild;
        /** Null while that card isn't visible. */
        CardInfo invitedBy;
        Instant createdAt;
        Instant expiresAt;
    }

    @Value
    public static class Request {
        long requestId;
        GuildCard guild;
        Instant createdAt;
        Instant expiresAt;
    }
}
