package io.tanio.player.events.application;

import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.common.events.ResultRecorded;
import io.tanio.player.me.application.MeService;
import io.tanio.player.progression.application.BattleRewards;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** ranking → player: a life was stored; the player gets its exp and gems (ranking.md §7). The event id is the life id. */
@Component
@RequiredArgsConstructor
class ResultRecordedHandler implements EventHandler<ResultRecorded> {

    private final MeService me;
    private final BattleRewards rewards;

    @Override
    public Class<ResultRecorded> type() {
        return ResultRecorded.class;
    }

    @Override
    public void handle(Event event, ResultRecorded data) {
        me.createIfMissing(event.getAggregateId()); // /play creates the player, but an event may be first after a db reset
        rewards.give(event.getAggregateId(), event.getEventId().toString(), data);
    }
}
