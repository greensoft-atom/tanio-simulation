package io.tanio.lobby.guild.application;

import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildRole;
import io.tanio.lobby.guild.domain.GuildStatus;
import io.tanio.lobby.guild.domain.JoinPolicy;
import java.time.Instant;
import java.util.List;
import lombok.Value;

/** A guild for admins (administration.md §4.5): every column; with the Guild War standing, members, requests and invites in the details. */
@Value
public class GuildAdminInfo {

    long guildId;
    String name;
    String tag;
    GuildStatus status;
    JoinPolicy joinPolicy;
    int minLevelToJoin;
    long leaderId;
    int level;
    long exp;
    int memberCount;
    int memberCap;
    long version;
    Instant createdAt;
    Instant disbandedAt;
    /** Only in the details: the rating of this season, its tier, the rated wars (D182). */
    GuildRatings.Standing war;
    List<Member> members;
    List<Open> requests;
    List<Open> invites;

    static GuildAdminInfo of(Guild g, int memberCap, GuildRatings.Standing war, List<Member> members, List<Open> requests,
            List<Open> invites) {
        return new GuildAdminInfo(g.getId(), g.getName(), g.getTag(), g.getStatus(), g.getJoinPolicy(), g.getMinLevelToJoin(),
                g.getLeaderId(), g.getLevel(), g.getExp(), g.getMemberCount(), memberCap, g.getVersion(), g.getCreatedAt(),
                g.getDisbandedAt(), war, members, requests, invites);
    }

    @Value
    public static class Member {
        long accountId;
        GuildRole role;
        Instant joinedAt;
    }

    /** An open request or invite. */
    @Value
    public static class Open {
        long id;
        long accountId;
        Instant createdAt;
        Instant expiresAt;
    }
}
