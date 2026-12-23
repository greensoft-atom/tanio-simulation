package io.tanio.lobby.guild.application;

import io.tanio.common.data.Cached;
import io.tanio.lobby.guild.domain.GuildLevelRule;
import io.tanio.lobby.guild.domain.GuildLevelRuleRepository;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Component;

/** The table guild_level_rule in memory (guild.md §2): member cap and exp per level. A change is seen after at most 60 s. */
@Component
public class GuildLevels {

    private final Cached<TreeMap<Integer, GuildLevelRule>> rules;

    GuildLevels(GuildLevelRuleRepository rows, Clock clock) {
        rules = new Cached<>("guild_level_rule", clock, () -> check(rows.findAll()));
    }

    public int memberCap(int level) {
        Map.Entry<Integer, GuildLevelRule> rule = rules.get().floorEntry(level);
        return rule == null ? 0 : rule.getValue().getMemberCap();
    }

    /** @return the exp from this level to the next one; 0 at the highest level */
    public long expToNext(int level) {
        TreeMap<Integer, GuildLevelRule> all = rules.get();
        GuildLevelRule rule = all.get(level);
        return rule == null || level >= all.lastKey() ? 0 : rule.getExpToNext();
    }

    /** The bonus of the treasury income of a match at this level, in % (guild.md §3): 2 per level. */
    public int treasuryBonusPct(int level) {
        Map.Entry<Integer, GuildLevelRule> rule = rules.get().floorEntry(level);
        return rule == null ? 0 : rule.getValue().getTreasuryBonusPct();
    }

    private static TreeMap<Integer, GuildLevelRule> check(List<GuildLevelRule> rows) {
        TreeMap<Integer, GuildLevelRule> byLevel = new TreeMap<>();
        rows.forEach(r -> byLevel.put(r.getLevel(), r));
        if (byLevel.isEmpty() || byLevel.firstKey() != 1 || byLevel.lastKey() != byLevel.size()) {
            throw new IllegalStateException("guild_level_rule: the levels must be 1, 2, 3 ... without a gap");
        }
        for (GuildLevelRule r : rows) {
            if (r.getMemberCap() < 1 || r.getExpToNext() < 1) {
                throw new IllegalStateException("guild_level_rule: level " + r.getLevel() + " needs member_cap and exp_to_next above 0");
            }
            if (r.getTreasuryBonusPct() < 0) {
                throw new IllegalStateException("guild_level_rule: level " + r.getLevel() + " has a treasury_bonus_pct below 0");
            }
        }
        return byLevel;
    }
}
