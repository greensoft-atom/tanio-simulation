package io.tanio.player.events.application;

import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.common.events.GuildMembershipChanged;
import io.tanio.player.me.application.MeService;
import io.tanio.player.profile.application.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** lobby → player: the player joined or left a guild (guild.md §9, D173). The account id is the aggregate id. */
@Component
@RequiredArgsConstructor
class GuildMembershipChangedHandler implements EventHandler<GuildMembershipChanged> {

    private final MeService me;
    private final ProfileService profiles;

    @Override
    public Class<GuildMembershipChanged> type() {
        return GuildMembershipChanged.class;
    }

    @Override
    public void handle(Event event, GuildMembershipChanged data) {
        me.createIfMissing(event.getAggregateId()); // a member always has a player row; only after a db reset it may be missing
        profiles.changeGuild(event.getAggregateId(), data.getGuildId(), data.getVersion());
    }
}
