package io.tanio.player.events.application;

import io.tanio.common.events.ContestRewardIssued;
import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.common.gamedata.Reward;
import io.tanio.player.liveops.application.RewardBoxService;
import io.tanio.player.me.application.MeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * lobby → player: the reward box of a guild contest (liveops.md §3, D181). The account id is the aggregate id. A reward that isn't
 * a gift makes no box (RewardBoxService.giveContest logs an ERROR): refused, it would hold back the player's other events for an hour.
 */
@Component
@RequiredArgsConstructor
class ContestRewardIssuedHandler implements EventHandler<ContestRewardIssued> {

    private final MeService me;
    private final RewardBoxService boxes;

    @Override
    public Class<ContestRewardIssued> type() {
        return ContestRewardIssued.class;
    }

    @Override
    public void handle(Event event, ContestRewardIssued data) {
        me.createIfMissing(event.getAggregateId()); // a member always has a player row; only after a db reset it may be missing
        boxes.giveContest(event.getAggregateId(), data.getContestId(), Reward.read(data.getReward()), data.getExpiresAt());
    }
}
