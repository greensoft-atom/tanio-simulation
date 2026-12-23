package io.tanio.player.wallet.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** All VIP levels together. It never changes after it was built. */
public class VipTable {

    private final List<VipRule> rules;

    public VipTable(List<VipRule> rows) {
        rules = new ArrayList<>(rows);
        rules.sort(Comparator.comparing(VipRule::getVipLevel));
        long points = -1;
        for (int i = 0; i < rules.size(); i++) {
            VipRule rule = rules.get(i);
            if (rule.getVipLevel() != i) {
                throw new IllegalStateException("vip_rule: level " + i + " is missing");
            }
            if (rule.getMinPoints() <= points) {
                throw new IllegalStateException("vip_rule: level " + i + " must need more points than the level before");
            }
            points = rule.getMinPoints();
        }
        if (rules.isEmpty() || rules.get(0).getMinPoints() != 0) {
            throw new IllegalStateException("vip_rule: level 0 with 0 points is missing. Was seed.sql loaded?");
        }
    }

    /** The bonus on every stat in battle for this VIP level, in percent (progression.md §4.2). A level above the table has the top one. */
    public int statBonusPct(int vipLevel) {
        return rule(vipLevel).getStatBonusPct();
    }

    /** The bonus on the gems of daily gifts and daily quests, in percent (economy-and-shop.md §7). */
    public int dailyRewardPct(int vipLevel) {
        return rule(vipLevel).getDailyRewardPct();
    }

    /** Daily quests on top of the normal number (liveops.md §2.2). */
    public int extraDailyQuests(int vipLevel) {
        return rule(vipLevel).getExtraDailyQuests();
    }

    private VipRule rule(int vipLevel) {
        return rules.get(Math.max(0, Math.min(vipLevel, rules.size() - 1)));
    }

    /** The highest level that these points are enough for. */
    public int levelAt(long points) {
        int level = 0;
        while (level + 1 < rules.size() && points >= rules.get(level + 1).getMinPoints()) {
            level++;
        }
        return level;
    }
}
