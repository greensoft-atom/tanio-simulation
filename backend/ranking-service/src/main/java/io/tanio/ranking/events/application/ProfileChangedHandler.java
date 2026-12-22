package io.tanio.ranking.events.application;

import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.common.events.ProfileChanged;
import io.tanio.ranking.boards.application.CardService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** player → ranking: the copy of the public card, a ban or a deletion hides the player on the boards (ranking.md §6). */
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
        cards.apply(event.getAggregateId(), data, event.getOccurredAt());
    }
}
