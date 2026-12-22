package io.tanio.player.progression.domain;

import io.tanio.common.data.Json;
import io.tanio.common.gamedata.Reward;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import lombok.Value;

/** All player levels together: grades, sums from level 1 up to each level, gifts. It never changes after it was built. */
public class LevelTable {

    private final List<PlayerLevelRule> rules;
    private final int[] featurePoints;
    private final int[] classChoices;
    private final List<Reward> gifts = new ArrayList<>();

    public LevelTable(List<PlayerLevelRule> rows, Json json) {
        rules = new ArrayList<>(rows);
        rules.sort(Comparator.comparing(PlayerLevelRule::getLevel));
        featurePoints = new int[rules.size() + 1];
        classChoices = new int[rules.size() + 1];
        for (int i = 0; i < rules.size(); i++) {
            PlayerLevelRule rule = rules.get(i);
            if (rule.getLevel() != i + 1) {
                throw new IllegalStateException("player_level_rule: level " + (i + 1) + " is missing");
            }
            check(rule);
            featurePoints[i + 1] = featurePoints[i] + rule.getFeaturePoints();
            classChoices[i + 1] = classChoices[i] + rule.getClassChoices();
            gifts.add(gift(rule, json));
        }
        if (rules.isEmpty()) {
            throw new IllegalStateException("player_level_rule is empty. Was seed.sql loaded?");
        }
    }

    private static void check(PlayerLevelRule rule) {
        if (rule.getExpToNext() <= 0) {
            throw new IllegalStateException("player_level_rule: level " + rule.getLevel() + " needs an exp_to_next above 0");
        }
        if (rule.getExtraCondition() != null) {
            throw new IllegalStateException("player_level_rule: level " + rule.getLevel() + " has an extra_condition. The code doesn't know any yet");
        }
    }

    private static Reward gift(PlayerLevelRule rule, Json json) {
        Reward gift = Reward.read(json.tree(rule.getReward()));
        if (gift.getExp() > 0 || !gift.getItems().isEmpty()) {
            throw new IllegalStateException("player_level_rule: the reward of level " + rule.getLevel() + " can only be gems");
        }
        return gift;
    }

    /** All levels, lowest first. */
    public List<PlayerLevelRule> rules() {
        return Collections.unmodifiableList(rules);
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

    /** Gems that the player gets once when reaching this level. */
    public Reward giftAt(int level) {
        return gifts.get(level - 1);
    }

    /**
     * Where a player is after getting exp. It can be several levels at once. At the highest level nothing is left over:
     * more exp counts only for the board.
     *
     * @param exp   the exp inside the level now
     * @param added above 0
     */
    public Position advance(int level, long exp, long added) {
        int newLevel = level;
        long rest = exp + added;
        while (newLevel < maxLevel() && rest >= rule(newLevel).getExpToNext()) {
            rest -= rule(newLevel).getExpToNext();
            newLevel++;
        }
        return new Position(newLevel, newLevel < maxLevel() ? rest : 0);
    }

    @Value
    public static class Position {
        int level;
        /** Inside the level. */
        long exp;
    }

    private PlayerLevelRule rule(int level) {
        return rules.get(Math.min(level, maxLevel()) - 1);
    }
}
