package io.tanio.player.events.application;

import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.common.events.GuildChanged;
import io.tanio.player.profile.application.GuildCards;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** lobby → player: name, tag or level of a guild (guild.md §9, D173), for the profile card. The guild id is the aggregate id. */
@Component
@RequiredArgsConstructor
class GuildChangedHandler implements EventHandler<GuildChanged> {

    private final GuildCards guilds;

    @Override
    public Class<GuildChanged> type() {
        return GuildChanged.class;
    }

    @Override
    public void handle(Event event, GuildChanged data) {
        guilds.apply(event.getAggregateId(), data);
    }
}
