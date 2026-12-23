package io.tanio.player.events.application;

import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.common.events.GuildPayoutIssued;
import io.tanio.player.me.application.MeService;
import io.tanio.player.wallet.application.GuildPayouts;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** lobby → player: blue gems from a guild's treasury (guild.md §3). The account id is the aggregate id. */
@Component
@RequiredArgsConstructor
class GuildPayoutIssuedHandler implements EventHandler<GuildPayoutIssued> {

    private final MeService me;
    private final GuildPayouts payouts;

    @Override
    public Class<GuildPayoutIssued> type() {
        return GuildPayoutIssued.class;
    }

    @Override
    public void handle(Event event, GuildPayoutIssued data) {
        me.createIfMissing(event.getAggregateId()); // a member always has a player row; only after a db reset it may be missing
        payouts.credit(event.getAggregateId(), data.getPayoutId(), data.getBlue());
    }
}
