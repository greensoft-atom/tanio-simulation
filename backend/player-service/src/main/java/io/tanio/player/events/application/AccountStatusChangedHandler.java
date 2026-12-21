package io.tanio.player.events.application;

import io.tanio.common.events.AccountStatusChanged;
import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.player.me.application.MeService;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.PlayerStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** A ban or its end: from now on the player can't change anything, or can again. */
@Component
@RequiredArgsConstructor
class AccountStatusChangedHandler implements EventHandler<AccountStatusChanged> {

    private final MeService me;
    private final ProfileService profiles;

    @Override
    public Class<AccountStatusChanged> type() {
        return AccountStatusChanged.class;
    }

    @Override
    public void handle(Event event, AccountStatusChanged data) {
        me.createIfMissing(event.getAggregateId()); // otherwise a banned account without a player would start as ACTIVE later
        profiles.changeStatus(event.getAggregateId(), PlayerStatus.valueOf(data.getStatus()), event.getOccurredAt());
    }
}
