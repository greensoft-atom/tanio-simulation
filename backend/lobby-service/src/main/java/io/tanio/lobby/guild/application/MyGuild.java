package io.tanio.lobby.guild.application;

import io.tanio.lobby.guild.domain.GuildRole;
import io.tanio.lobby.guild.domain.GuildStatus;
import io.tanio.lobby.social.application.CardInfo;
import java.time.Instant;
import java.util.List;
import lombok.Value;

/**
 * GET /social/guild: my guild with its members, their roles and presence; the open requests and invites only for the leader and the
 * vices. Status CREATING: the fee isn't settled yet (database.md §5); it becomes ACTIVE, or the guild is gone, within minutes.
 */
@Value
public class MyGuild {

    GuildCard guild;
    GuildStatus status;
    long exp;
    /** 0 at the highest level. */
    long expToNext;
    GuildRole myRole;
    /** Guild War: the rating of this season, its tier, the rated wars (D182). */
    GuildRatings.Standing war;
    List<Member> members;
    List<Request> requests;
    List<Invite> invites;

    @Value
    public static class Member {
        CardInfo card;
        GuildRole role;
        Instant joinedAt;
        /** As in presence pushes; null for a member with a block between us. */
        Object presence;
    }

    @Value
    public static class Request {
        long requestId;
        CardInfo card;
        Instant createdAt;
        Instant expiresAt;
    }

    @Value
    public static class Invite {
        long inviteId;
        CardInfo card;
        long invitedBy;
        Instant createdAt;
        Instant expiresAt;
    }
}
