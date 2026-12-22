package io.tanio.game.data;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Collections;
import java.util.List;
import lombok.Value;

/**
 * Battle levels inside one life (progression.md §2): the exp curve of the client, skill points, class and buff choices.
 * The exp table is calculated from the bands exactly as the client does (GameController.ExpPerLevel).
 */
public final class Levels {

    /** The total exp at the end of a band. Inside a band the exp per level grows linearly. */
    @Value
    public static class ExpBand {
        int lastLevel;
        double totalExp;
    }

    private final int max;
    private final List<ExpBand> expBands;
    private final List<Integer> skillPoints;
    private final int maxPointsPerStat;
    private final List<Integer> classChoiceLevels;
    private final int buffLevel;
    private final double respawnLevelFactor;
    /** totalExp[level] = exp needed to reach the level; index 0 isn't used. */
    private final double[] totalExp;

    @JsonCreator
    Levels(@JsonProperty("max") int max, @JsonProperty("expBands") List<ExpBand> expBands,
            @JsonProperty("skillPoints") List<Integer> skillPoints, @JsonProperty("maxPointsPerStat") int maxPointsPerStat,
            @JsonProperty("classChoiceLevels") List<Integer> classChoiceLevels, @JsonProperty("buffLevel") int buffLevel,
            @JsonProperty("respawnLevelFactor") double respawnLevelFactor) {
        this.max = max;
        this.expBands = expBands == null ? Collections.emptyList() : Collections.unmodifiableList(expBands);
        this.skillPoints = skillPoints == null ? Collections.emptyList() : Collections.unmodifiableList(skillPoints);
        this.maxPointsPerStat = maxPointsPerStat;
        this.classChoiceLevels = classChoiceLevels == null ? Collections.emptyList() : Collections.unmodifiableList(classChoiceLevels);
        this.buffLevel = buffLevel;
        this.respawnLevelFactor = respawnLevelFactor;
        this.totalExp = calculateTotalExp(max, this.expBands);
    }

    /** The client's formula: band i spreads its exp over its levels in the ratio 1 : 2 : 3 : … */
    private static double[] calculateTotalExp(int max, List<ExpBand> bands) {
        double[] result = new double[Math.max(max, 1) + 1];
        int band = 0;
        for (int level = 1; level < max && band < bands.size(); level++) {
            while (band < bands.size() && level > bands.get(band).getLastLevel()) {
                band++;
            }
            if (band == bands.size()) {
                break;
            }
            int low = band == 0 ? 0 : bands.get(band - 1).getLastLevel();
            double lowExp = band == 0 ? 0 : bands.get(band - 1).getTotalExp();
            int n = bands.get(band).getLastLevel() - low;
            double toNext = (bands.get(band).getTotalExp() - lowExp) / (n / 2.0 * (n + 1)) * (level - low);
            result[level + 1] = result[level] + toNext;
        }
        return result;
    }

    public int getMax() {
        return max;
    }

    public List<ExpBand> getExpBands() {
        return expBands;
    }

    /** Points gained on reaching each level: index 0 is level 1. */
    public List<Integer> getSkillPoints() {
        return skillPoints;
    }

    public int getMaxPointsPerStat() {
        return maxPointsPerStat;
    }

    /** The battle level of each tier's class choice: index 0 is tier 1. */
    public List<Integer> getClassChoiceLevels() {
        return classChoiceLevels;
    }

    public int getBuffLevel() {
        return buffLevel;
    }

    public double getRespawnLevelFactor() {
        return respawnLevelFactor;
    }

    /** The exp needed to reach the level (1 to max) from level 1. */
    public double totalExp(int level) {
        return totalExp[checkLevel(level)];
    }

    /** The level of a tank with this much exp. */
    public int levelFor(double exp) {
        int level = 1;
        while (level < max && totalExp[level + 1] <= exp) {
            level++;
        }
        return level;
    }

    /** All skill points that a tank of this level has got. */
    public int skillPointsAt(int level) {
        int sum = 0;
        for (int i = 0; i < checkLevel(level); i++) {
            sum += skillPoints.get(i);
        }
        return sum;
    }

    /** The level of the next life after a death at this level: max(1, floor((level − 1) × factor)). */
    public int respawnLevel(int level) {
        return Math.max(1, (int) Math.floor((checkLevel(level) - 1) * respawnLevelFactor));
    }

    /** The level at which a class of this tier (1–3) can be chosen. */
    public int classChoiceLevel(int tier) {
        return classChoiceLevels.get(tier - 1);
    }

    private int checkLevel(int level) {
        if (level < 1 || level > max) {
            throw new IllegalArgumentException("There's no battle level " + level);
        }
        return level;
    }

    void check(String file, Problems problems) {
        problems.check(max >= 2 && max <= 255, file, "levels.max must be 2 to 255 (one byte in the protocol)");
        boolean bandsGrow = !expBands.isEmpty();
        for (int i = 0; i < expBands.size(); i++) {
            ExpBand band = expBands.get(i);
            ExpBand before = i == 0 ? new ExpBand(0, 0) : expBands.get(i - 1);
            bandsGrow &= band.getLastLevel() > before.getLastLevel() && band.getTotalExp() > before.getTotalExp();
        }
        problems.check(bandsGrow, file, "levels.expBands: lastLevel and totalExp must grow from band to band");
        problems.check(!expBands.isEmpty() && expBands.get(expBands.size() - 1).getLastLevel() == max - 1, file,
                "levels.expBands: the last band ends at level max − 1");
        problems.check(skillPoints.size() == max, file, "levels.skillPoints needs one number per level, " + max);
        int sum = skillPoints.stream().mapToInt(Integer::intValue).sum();
        problems.check(skillPoints.stream().allMatch(p -> p >= 0) && !skillPoints.isEmpty() && skillPoints.get(0) == 0, file,
                "levels.skillPoints can't be negative, and level 1 gives none");
        problems.check(maxPointsPerStat >= 1 && sum <= maxPointsPerStat * Stat.values().length, file,
                "levels: more skill points (" + sum + ") than the stats can take");
        problems.check(classChoiceLevels.size() == TankClasses.MAX_TIER && isRising(classChoiceLevels) && classChoiceLevels.get(0) >= 2
                && classChoiceLevels.get(TankClasses.MAX_TIER - 1) <= max, file, "levels.classChoiceLevels: 3 rising levels from 2 to max");
        problems.check(buffLevel >= 2 && buffLevel <= max, file, "levels.buffLevel must be 2 to max");
        problems.check(respawnLevelFactor >= 0 && respawnLevelFactor < 1, file, "levels.respawnLevelFactor must be 0 to under 1");
    }

    private static boolean isRising(List<Integer> values) {
        for (int i = 1; i < values.size(); i++) {
            if (values.get(i) <= values.get(i - 1)) {
                return false;
            }
        }
        return true;
    }
}
