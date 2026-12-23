package io.tanio.player.liveops.application;

import io.tanio.common.data.Cached;
import io.tanio.common.data.Json;
import io.tanio.player.liveops.domain.DailyLoginRuleRepository;
import io.tanio.player.liveops.domain.DailyLoginTable;
import io.tanio.player.shop.application.RewardService;
import java.time.Clock;
import org.springframework.stereotype.Component;

/** Keeps the 7 days of the login calendar in memory. A change in the table is seen after at most 60 seconds. */
@Component
class DailyLoginTableCache {

    private final Cached<DailyLoginTable> table;

    /** Every day is checked like a gift of an admin, so a look or an unknown item can't keep a player on one day for ever. */
    DailyLoginTableCache(DailyLoginRuleRepository rules, RewardService rewards, Json json, Clock clock) {
        table = new Cached<>("daily_login_rule", clock, () -> {
            DailyLoginTable read = new DailyLoginTable(rules.findAll(), json);
            for (int day = 1; day <= DailyLoginTable.DAYS; day++) {
                try {
                    rewards.checkGift(read.reward(day));
                } catch (IllegalArgumentException e) {
                    throw new IllegalStateException("daily_login_rule, day " + day + ": " + e.getMessage(), e);
                }
            }
            return read;
        });
    }

    DailyLoginTable get() {
        return table.get();
    }
}
