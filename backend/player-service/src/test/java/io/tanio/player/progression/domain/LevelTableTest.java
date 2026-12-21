package io.tanio.player.progression.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.data.Json;
import io.tanio.player.progression.domain.LevelTable.Position;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class LevelTableTest {

    private static final Json JSON = new Json(new ObjectMapper());

    /** The same rules as in db/seed.sql (docs/backend/progression.md, section 3). */
    private static List<PlayerLevelRule> rules() {
        List<PlayerLevelRule> rules = new ArrayList<>();
        for (int level = 1; level <= 100; level++) {
            boolean newGrade = (level - 1) % 5 == 0;
            boolean choice = Arrays.asList(1, 15, 30, 45, 60, 75, 90).contains(level);
            rules.add(new PlayerLevelRule(level, 1 + (level - 1) / 5, 100L + 80 * (level - 1), newGrade ? 0 : 1, choice ? 1 : 0, null,
                    newGrade && level > 1 ? "{\"blue\": " + 50 * (1 + (level - 1) / 5) + "}" : null));
        }
        return rules;
    }

    @Test
    void newPlayer() {
        LevelTable table = new LevelTable(rules(), JSON);
        assertThat(table.gradeAt(1)).isEqualTo(1);
        assertThat(table.expToNext(1)).isEqualTo(100);
        assertThat(table.featurePointsUpTo(1)).isZero();
        assertThat(table.classChoicesUpTo(1)).isEqualTo(1);
    }

    @Test
    void level22() {
        LevelTable table = new LevelTable(rules(), JSON);
        assertThat(table.gradeAt(22)).isEqualTo(5);
        assertThat(table.featurePointsUpTo(22)).isEqualTo(17);
        assertThat(table.classChoicesUpTo(22)).isEqualTo(2);
    }

    @Test
    void highestLevel() {
        LevelTable table = new LevelTable(rules(), JSON);
        assertThat(table.gradeAt(100)).isEqualTo(20);
        assertThat(table.expToNext(100)).isZero();
        assertThat(table.featurePointsUpTo(100)).isEqualTo(80);
        assertThat(table.classChoicesUpTo(100)).isEqualTo(7);
    }

    @Test
    void refusesATableWithAHole() {
        List<PlayerLevelRule> rules = rules();
        rules.remove(41);
        assertThatThrownBy(() -> new LevelTable(rules, JSON)).hasMessageContaining("level 42 is missing");
        assertThatThrownBy(() -> new LevelTable(Collections.emptyList(), JSON)).hasMessageContaining("empty");
    }

    @Test
    void expAndLevelUps() {
        LevelTable table = new LevelTable(rules(), JSON);
        assertThat(table.advance(1, 0, 99)).isEqualTo(new Position(1, 99));
        assertThat(table.advance(1, 99, 1)).isEqualTo(new Position(2, 0));
        assertThat(table.advance(1, 0, 500)).as("100 + 180, and 220 of the 260 of level 3").isEqualTo(new Position(3, 220));
        assertThat(table.advance(1, 0, 397_979)).isEqualTo(new Position(99, 7_939));
        assertThat(table.advance(1, 0, 397_980)).as("the sum in progression.md 3.1").isEqualTo(new Position(100, 0));
        assertThat(table.advance(99, 7_000, 1_000_000)).as("nothing is left over at the end").isEqualTo(new Position(100, 0));
        assertThat(table.advance(100, 0, 500)).isEqualTo(new Position(100, 0));
    }

    @Test
    void giftsOfNewGrades() {
        LevelTable table = new LevelTable(rules(), JSON);
        assertThat(table.giftAt(1).getBlue()).isZero();
        assertThat(table.giftAt(6).getBlue()).isEqualTo(100);
        assertThat(table.giftAt(7).getBlue()).isZero();
        assertThat(table.giftAt(96).getBlue()).isEqualTo(1000);
    }

    @Test
    void refusesWhatTheCodeCannotDo() {
        assertThatThrownBy(() -> with(new PlayerLevelRule(3, 1, 0L, 1, 0, null, null))).hasMessageContaining("exp_to_next");
        assertThatThrownBy(() -> with(new PlayerLevelRule(3, 1, 260L, 1, 0, "{}", null))).hasMessageContaining("extra_condition");
        assertThatThrownBy(() -> with(new PlayerLevelRule(3, 1, 260L, 1, 0, null, "{\"exp\": 5}"))).hasMessageContaining("only be gems");
        assertThatThrownBy(() -> with(new PlayerLevelRule(3, 1, 260L, 1, 0, null, "{\"bleu\": 5}"))).hasMessageContaining("'bleu' isn't known");
    }

    private static void with(PlayerLevelRule rule) {
        List<PlayerLevelRule> rules = rules();
        rules.set(rule.getLevel() - 1, rule);
        new LevelTable(rules, JSON);
    }
}
