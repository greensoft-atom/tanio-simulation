package io.tanio.player.progression.application;

import lombok.Value;

/** Where a player is on the way to the next level, and what is waiting to be used. */
@Value
public class LevelInfo {
    int level;
    int grade;
    /** Inside the level. */
    long exp;
    /** 0 at the highest level. */
    long expToNext;
    int freeFeaturePoints;
    int freeClassChoices;
}
