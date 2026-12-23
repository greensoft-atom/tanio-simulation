package io.tanio.player.profile.application;

import io.tanio.player.profile.domain.GuildCard;
import lombok.Value;

/** A guild as others see it on the profile card (D173); GET /social/guilds/{id} of the lobby has more. */
@Value
public class GuildInfo {
    long id;
    String name;
    String tag;
    int level;

    static GuildInfo of(GuildCard card) {
        return new GuildInfo(card.getGuildId(), card.getName(), card.getTag(), card.getLevel());
    }
}
