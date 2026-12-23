package io.tanio.lobby.events.application;

import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.common.events.MatchRecorded;
import io.tanio.lobby.guild.application.GuildTreasury;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** A counted match from ranking: guild stats and treasury income (guild.md §3, D172). The event id is the match id. */
@Component
@RequiredArgsConstructor
class MatchRecordedHandler implements EventHandler<MatchRecorded> {

    private final GuildTreasury treasury;

    @Override
    public Class<MatchRecorded> type() {
        return MatchRecorded.class;
    }

    @Override
    public void handle(Event event, MatchRecorded data) {
        treasury.matchRecorded(data);
    }
}
