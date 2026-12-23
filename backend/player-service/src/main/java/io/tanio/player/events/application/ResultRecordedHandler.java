package io.tanio.player.events.application;

import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.common.events.ResultRecorded;
import io.tanio.player.liveops.application.QuestService;
import io.tanio.player.me.application.MeService;
import io.tanio.player.progression.application.BattleRewards;
import io.tanio.player.shop.application.BattleUses;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * ranking → player: a life was stored; its equipment uses leave the inventory (D143), the player gets its exp and gems (ranking.md
 * §7), and it counts for the quests (D160), unless it was in a friendly guild match (D165). The event id is the life id, so the
 * inbox keeps a life from counting twice.
 */
@Component
@RequiredArgsConstructor
class ResultRecordedHandler implements EventHandler<ResultRecorded> {

    private final MeService me;
    private final BattleUses battleUses;
    private final BattleRewards rewards;
    private final QuestService quests;

    @Override
    public Class<ResultRecorded> type() {
        return ResultRecorded.class;
    }

    @Override
    public void handle(Event event, ResultRecorded data) {
        me.createIfMissing(event.getAggregateId()); // /play creates the player, but an event may be first after a db reset
        battleUses.take(event.getAggregateId(), event.getEventId().toString(), data.getItemsUsed());
        boolean given = rewards.give(event.getAggregateId(), event.getEventId().toString(), data);
        if (given && !Boolean.TRUE.equals(data.getFriendly())) { // a challenge counts for no quest (D165)
            quests.record(event.getAggregateId(), data);
        }
    }
}
