package io.tanio.player.events.application;

import io.tanio.common.events.AccountRegistered;
import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.player.me.application.MeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** A new account: creates the player, if the first request of the player hasn't done it already. */
@Component
@RequiredArgsConstructor
class AccountRegisteredHandler implements EventHandler<AccountRegistered> {

    private final MeService me;

    @Override
    public Class<AccountRegistered> type() {
        return AccountRegistered.class;
    }

    @Override
    public void handle(Event event, AccountRegistered data) {
        me.createIfMissing(event.getAggregateId());
    }
}
