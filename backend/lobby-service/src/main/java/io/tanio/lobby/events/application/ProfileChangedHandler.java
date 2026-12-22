package io.tanio.lobby.events.application;

import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.common.events.ProfileChanged;
import io.tanio.lobby.social.application.CardService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** player → lobby: the copy of the public card for friends, requests and search; a ban or a deletion hides it (lobby.md §8). */
@Component
@RequiredArgsConstructor
class ProfileChangedHandler implements EventHandler<ProfileChanged> {

    private final CardService cards;

    @Override
    public Class<ProfileChanged> type() {
        return ProfileChanged.class;
    }

    @Override
    public void handle(Event event, ProfileChanged data) {
        cards.apply(event.getAggregateId(), data);
    }
}
