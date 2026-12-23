package io.tanio.lobby.events.application;

import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.common.events.ResultRecorded;
import io.tanio.lobby.contest.application.ContestPoints;
import io.tanio.lobby.guild.application.GuildExp;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * ranking → lobby: a life of a guild member (guild.md §7): the guild exp, then the points of running points events (D185). The event
 * id is the life id, so it counts once.
 */
@Component
@RequiredArgsConstructor
class ResultRecordedHandler implements EventHandler<ResultRecorded> {

    private final GuildExp guildExp;
    private final ContestPoints contestPoints;

    @Override
    public Class<ResultRecorded> type() {
        return ResultRecorded.class;
    }

    @Override
    public void handle(Event event, ResultRecorded data) {
        guildExp.result(event.getAggregateId(), data);
        contestPoints.result(event.getAggregateId(), data);
    }
}
