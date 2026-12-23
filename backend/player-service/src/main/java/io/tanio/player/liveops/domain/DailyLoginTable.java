package io.tanio.player.liveops.domain;

import io.tanio.common.data.Json;
import io.tanio.common.gamedata.Reward;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** The 7 days of the login calendar. It never changes after it was built. */
public class DailyLoginTable {

    public static final int DAYS = 7;

    private final List<Reward> rewards = new ArrayList<>();

    public DailyLoginTable(List<DailyLoginRule> rows, Json json) {
        List<DailyLoginRule> sorted = new ArrayList<>(rows);
        sorted.sort(Comparator.comparing(DailyLoginRule::getDay));
        for (int i = 0; i < sorted.size(); i++) {
            if (sorted.get(i).getDay() != i + 1) {
                throw new IllegalStateException("daily_login_rule: day " + (i + 1) + " is missing, or there's a day " + sorted.get(i).getDay());
            }
            rewards.add(Reward.read(json.tree(sorted.get(i).getReward())));
        }
        if (rewards.size() != DAYS) {
            throw new IllegalStateException("daily_login_rule needs the days 1 to " + DAYS + ", it has " + rewards.size() + ". Was seed.sql loaded?");
        }
    }

    /** @param day 1–7 */
    public Reward reward(int day) {
        return rewards.get(day - 1);
    }

    public List<Reward> all() {
        return Collections.unmodifiableList(rewards);
    }
}
