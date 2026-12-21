package io.tanio.player.progression.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class FeatureTableTest {

    /** The same rules as in db/seed.sql (docs/backend/progression.md, section 4.1). */
    private static List<FeatureRule> rules() {
        List<FeatureRule> rules = new ArrayList<>();
        for (int feature = 0; feature < 8; feature++) {
            for (int level = 1; level <= 10; level++) {
                rules.add(new FeatureRule(feature, level, 2 * level - 1, 100L * level, 10L * level, 2 * level));
            }
        }
        return rules;
    }

    @Test
    void findsRules() {
        FeatureTable table = new FeatureTable(rules());
        assertThat(table.rule(7, 10).get().getPriceBlue()).isEqualTo(1000);
        assertThat(table.rule(7, 11)).isEmpty();
        assertThat(table.rule(8, 1)).isEmpty();
        assertThat(table.bonusPct(0, 0)).isZero();
        assertThat(table.bonusPct(0, 4)).isEqualTo(8);
        assertThat(table.bonusPct(0, 12)).as("the table got shorter").isEqualTo(20);
    }

    @Test
    void refusesBrokenTables() {
        assertThatThrownBy(() -> new FeatureTable(Collections.emptyList())).hasMessageContaining("seed.sql");
        List<FeatureRule> hole = rules();
        hole.remove(23);
        assertThatThrownBy(() -> new FeatureTable(hole)).hasMessageContaining("feature_rule");
        List<FeatureRule> wrongLevel = rules();
        wrongLevel.set(23, new FeatureRule(2, 40, 1, 1L, 1L, 1));
        assertThatThrownBy(() -> new FeatureTable(wrongLevel)).hasMessageContaining("feature 2 level 4 is missing");
        List<FeatureRule> free = rules();
        free.set(0, new FeatureRule(0, 1, 1, 0L, 10L, 2));
        assertThatThrownBy(() -> new FeatureTable(free)).hasMessageContaining("prices above 0");
    }
}
