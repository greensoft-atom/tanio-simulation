package io.tanio.player.progression.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** All player levels together, with the sums from level 1 up to each level. It never changes after it was built. */
public class LevelTable {

    private final List<PlayerLevelRule> rules;
    private final int[] featurePoints;
    private final int[] classChoices;

    public LevelTable(List<PlayerLevelRule> rows) {
        rules = new ArrayList<>(rows);
        rules.sort(Comparator.comparing(PlayerLevelRule::getLevel));
        featurePoints = new int[rules.size() + 1];
        classChoices = new int[rules.size() + 1];
        for (int i = 0; i < rules.size(); i++) {
            PlayerLevelRule rule = rules.get(i);
            if (rule.getLevel() != i + 1) {
                throw new IllegalStateException("player_level_rule: level " + (i + 1) + " is missing");
            }
            featurePoints[i + 1] = featurePoints[i] + rule.getFeaturePoints();
            classChoices[i + 1] = classChoices[i] + rule.getClassChoices();
        }
        if (rules.isEmpty()) {
            throw new IllegalStateException("player_level_rule is empty. Was seed.sql loaded?");
        }
    }

    public int maxLevel() {
        return rules.size();
    }

    public int gradeAt(int level) {
        return rule(level).getGrade();
    }

    /** Exp needed inside this level to reach the next one, or 0 at the highest level. */
    public long expToNext(int level) {
        return level >= maxLevel() ? 0 : rule(level).getExpToNext();
    }

    /** Feature points that a player of this level has received so far. */
    public int featurePointsUpTo(int level) {
        return featurePoints[rule(level).getLevel()];
    }

    /** Tank class choices that a player of this level has received so far. */
    public int classChoicesUpTo(int level) {
        return classChoices[rule(level).getLevel()];
    }

    private PlayerLevelRule rule(int level) {
        return rules.get(Math.min(level, maxLevel()) - 1);
    }
}
