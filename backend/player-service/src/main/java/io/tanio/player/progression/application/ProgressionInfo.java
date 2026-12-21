package io.tanio.player.progression.application;

import lombok.Value;

@Value
public class ProgressionInfo {

    int grade;
    long expToNext;
    int freeFeaturePoints;
    int freeClassChoices;
    int cannonLevel;
    int cannonStars;
}
