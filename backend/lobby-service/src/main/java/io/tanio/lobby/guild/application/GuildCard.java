package io.tanio.lobby.guild.application;

import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.JoinPolicy;
import io.tanio.lobby.social.application.CardInfo;
import java.time.Instant;
import lombok.Value;

/** What everybody sees of a guild: in the search, on its card, with an invite or a request (http-api.md). */
@Value
public class GuildCard {

    long guildId;
    String name;
    String tag;
    int level;
    int members;
    int memberCap;
    JoinPolicy joinPolicy;
    int minLevelToJoin;
    /** Null while the leader's card isn't visible. */
    CardInfo leader;
    Instant createdAt;

    static GuildCard of(Guild g, int memberCap, CardInfo leader) {
        return new GuildCard(g.getId(), g.getName(), g.getTag(), g.getLevel(), g.getMemberCount(), memberCap, g.getJoinPolicy(),
                g.getMinLevelToJoin(), leader, g.getCreatedAt());
    }
}
