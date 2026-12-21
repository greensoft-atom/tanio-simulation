package io.tanio.player.progression.application;

import io.tanio.common.data.Cached;
import io.tanio.player.progression.domain.LevelTable;
import io.tanio.player.progression.domain.PlayerLevelRuleRepository;
import java.time.Clock;
import org.springframework.stereotype.Component;

/** Keeps the level table in memory. A change in the database is seen after at most 60 seconds. */
@Component
class LevelTableCache {

    private final Cached<LevelTable> table;

    LevelTableCache(PlayerLevelRuleRepository rules, Clock clock) {
        table = new Cached<>("player_level_rule", clock, () -> new LevelTable(rules.findAll()));
    }

    LevelTable get() {
        return table.get();
    }
}
