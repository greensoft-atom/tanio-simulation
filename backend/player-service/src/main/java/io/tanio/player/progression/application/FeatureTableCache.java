package io.tanio.player.progression.application;

import io.tanio.common.data.Cached;
import io.tanio.player.progression.domain.FeatureRuleRepository;
import io.tanio.player.progression.domain.FeatureTable;
import java.time.Clock;
import org.springframework.stereotype.Component;

/** Keeps the prices and bonuses of the cannon features in memory. A change in the database is seen after at most 60 seconds. */
@Component
class FeatureTableCache {

    private final Cached<FeatureTable> table;

    FeatureTableCache(FeatureRuleRepository rules, Clock clock) {
        table = new Cached<>("feature_rule", clock, () -> new FeatureTable(rules.findAll()));
    }

    FeatureTable get() {
        return table.get();
    }
}
