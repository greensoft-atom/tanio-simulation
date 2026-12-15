package io.tanio.player.progression.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class LevelTableTest {

    /** The same rules as in db/seed.sql (docs/backend/progression.md, section 3). */
    private static List<PlayerLevelRule> rules() {
        List<PlayerLevelRule> rules = new ArrayList<>();
        for (int level = 1; level <= 100; level++) {
            boolean newGrade = (level - 1) % 5 == 0;
            boolean choice = Arrays.asList(1, 15, 30, 45, 60, 75, 90).contains(level);
            rules.add(new PlayerLevelRule(level, 1 + (level - 1) / 5, 100L + 80 * (level - 1), newGrade ? 0 : 1, choice ? 1 : 0, null, null));
        }
        return rules;
    }

    @Test
    void newPlayer() {
        LevelTable table = new LevelTable(rules());
        assertThat(table.gradeAt(1)).isEqualTo(1);
        assertThat(table.expToNext(1)).isEqualTo(100);
        assertThat(table.featurePointsUpTo(1)).isZero();
        assertThat(table.classChoicesUpTo(1)).isEqualTo(1);
    }

    @Test
    void level22() {
        LevelTable table = new LevelTable(rules());
        assertThat(table.gradeAt(22)).isEqualTo(5);
        assertThat(table.featurePointsUpTo(22)).isEqualTo(17);
        assertThat(table.classChoicesUpTo(22)).isEqualTo(2);
    }

    @Test
    void highestLevel() {
        LevelTable table = new LevelTable(rules());
        assertThat(table.gradeAt(100)).isEqualTo(20);
        assertThat(table.expToNext(100)).isZero();
        assertThat(table.featurePointsUpTo(100)).isEqualTo(80);
        assertThat(table.classChoicesUpTo(100)).isEqualTo(7);
    }

    @Test
    void refusesATableWithAHole() {
        List<PlayerLevelRule> rules = rules();
        rules.remove(41);
        assertThatThrownBy(() -> new LevelTable(rules)).hasMessageContaining("level 42 is missing");
        assertThatThrownBy(() -> new LevelTable(Collections.emptyList())).hasMessageContaining("empty");
    }
}
