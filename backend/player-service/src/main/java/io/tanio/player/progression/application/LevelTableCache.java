package io.tanio.player.progression.application;

import io.tanio.player.progression.domain.LevelTable;
import io.tanio.player.progression.domain.PlayerLevelRuleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Keeps the level table in memory. A change in the database is seen after at most 60 seconds. */
@Component
@RequiredArgsConstructor
public class LevelTableCache {

    private static final long CACHE_MILLIS = 60_000;

    private final PlayerLevelRuleRepository rules;
    private volatile LevelTable table;
    private volatile long readAt;

    public LevelTable get() {
        LevelTable result = table;
        if (result == null || System.currentTimeMillis() - readAt > CACHE_MILLIS) {
            result = new LevelTable(rules.findAll());
            table = result;
            readAt = System.currentTimeMillis();
        }
        return result;
    }
}
