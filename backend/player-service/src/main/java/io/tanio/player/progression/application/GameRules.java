package io.tanio.player.progression.application;

import java.util.List;
import lombok.Value;

/** The answer of GET /progression/rules: what the client needs to show levels, prices and the class tree (D109). */
@Value
public class GameRules {

    List<Level> levels;
    /** The 8 cannon features with all their levels. */
    List<Feature> features;
    /** In the order of the tree: every parent before its children. */
    List<TankClass> tankClasses;
    ArenaGem arenaGem;

    @Value
    public static class Level {
        int level;
        int grade;
        /** Exp inside this level up to the next one. 0 at the highest level. */
        long expToNext;
        /** Feature points that this level gives. */
        int featurePoints;
        /** Free tank class choices that this level gives. */
        int classChoices;
        /** The gift when the level is reached. */
        long giftBlue;
        long giftRed;
    }

    @Value
    public static class Feature {
        int feature;
        int level;
        int requiredGrade;
        long priceBlue;
        long priceRed;
        int bonusPct;
    }

    @Value
    public static class TankClass {
        String id;
        String name;
        int tier;
        /** Empty only for Simple. */
        String parent;
        /** Free for everybody: it needs no choice and no gems. */
        boolean free;
    }

    /** The gems that lie in the arena. */
    @Value
    public static class ArenaGem {
        int bluePerGem;
        /** The most blue gems from the arena per game day. */
        int dailyCapBlue;
    }
}
