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

    /** A guild match pays by its own rules, not with the income of the team modes (guild-battles.md §6; step 4g, part 2). */
    @Override
    public void handle(Event event, MatchRecorded data) {
        if (data.getGuildMatchId() == null) {
            treasury.matchRecorded(data);
        }
    }
}
