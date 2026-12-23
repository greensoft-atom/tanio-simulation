package io.tanio.lobby.events.application;

import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.common.events.MatchRecorded;
import io.tanio.lobby.guild.application.GuildTreasury;
import io.tanio.lobby.guild.application.GuildWarResults;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * A match from ranking (the event id is the match id): a counted match of a team mode gives guild stats and treasury income (guild.md
 * §3, D172); a guild match ends in the lobby with its own rewards (guild-battles.md §6, D175).
 */
@Component
@RequiredArgsConstructor
class MatchRecordedHandler implements EventHandler<MatchRecorded> {

    private final GuildTreasury treasury;
    private final GuildWarResults guildWars;

    @Override
    public Class<MatchRecorded> type() {
        return MatchRecorded.class;
    }

    @Override
    public void handle(Event event, MatchRecorded data) {
        if (data.getGuildMatchId() == null) {
            treasury.matchRecorded(data);
        } else {
            guildWars.recorded(data);
        }
    }
}
