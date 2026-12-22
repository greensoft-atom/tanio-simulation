package io.tanio.player.progression.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** All levels of the 8 cannon features. It never changes after it was built. */
public class FeatureTable {

    /** The 8 stats of the game client, in its order: see {@code UpgradeType} and docs/backend/progression.md, section 2.2. */
    public static final int FEATURES = 8;

    private final Map<FeatureRule.Key, FeatureRule> rules = new HashMap<>();
    private final int maxLevel;

    public FeatureTable(List<FeatureRule> rows) {
        for (FeatureRule row : rows) {
            rules.put(new FeatureRule.Key(row.getFeature(), row.getLevel()), row);
        }
        maxLevel = rows.size() / FEATURES;
        for (int feature = 0; feature < FEATURES; feature++) {
            for (int level = 1; level <= maxLevel; level++) {
                FeatureRule rule = rule(feature, level).orElse(null);
                if (rule == null) {
                    throw new IllegalStateException("feature_rule: feature " + feature + " level " + level + " is missing");
                }
                if (rule.getPriceBlue() <= 0 || rule.getPriceRed() <= 0) {
                    throw new IllegalStateException("feature_rule: feature " + feature + " level " + level + " needs prices above 0");
                }
            }
        }
        if (maxLevel == 0 || rows.size() != maxLevel * FEATURES) {
            throw new IllegalStateException("feature_rule must have the same levels for the features 0-7. Was seed.sql loaded?");
        }
    }

    /** All rules: feature 0 level 1, feature 0 level 2, …, feature 7 at the highest level. */
    public List<FeatureRule> all() {
        List<FeatureRule> all = new ArrayList<>(rules.values());
        all.sort(Comparator.comparing(FeatureRule::getFeature).thenComparing(FeatureRule::getLevel));
        return all;
    }

    public boolean hasFeature(int feature) {
        return feature >= 0 && feature < FEATURES;
    }

    /** Empty = there's no such level: level 0, or above the highest one. */
    public Optional<FeatureRule> rule(int feature, int level) {
        return Optional.ofNullable(rules.get(new FeatureRule.Key(feature, level)));
    }

    /** The bonus in percent. If the table got shorter later, the highest bonus of the table counts. */
    public int bonusPct(int feature, int level) {
        return rule(feature, Math.min(level, maxLevel)).map(FeatureRule::getBonusPct).orElse(0);
    }
}
