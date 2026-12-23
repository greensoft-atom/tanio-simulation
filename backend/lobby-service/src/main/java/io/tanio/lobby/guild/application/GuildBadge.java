package io.tanio.lobby.guild.application;

import io.tanio.lobby.guild.domain.Guild;
import lombok.Value;

/** A guild in a list: challenges, boards, guild matches. The tag is null for a disbanded guild. */
@Value
public class GuildBadge {
    long guildId;
    String name;
    String tag;
    int level;

    static GuildBadge of(Guild g) {
        return new GuildBadge(g.getId(), g.getName(), g.getTag(), g.getLevel());
    }

    static GuildBadge unknown(long guildId) {
        return new GuildBadge(guildId, "?", null, 0);
    }
}
