package io.tanio.player.progression.application;

import java.util.List;
import lombok.Value;

/** The cannon of a player, read-only: everything that the upgrade page needs, except the gems. */
@Value
public class CannonInfo {
    /** Sum of the 8 feature levels. */
    int level;
    int stars;
    /** The grade of the player. It opens the feature levels. */
    int grade;
    int freeFeaturePoints;
    /** Always 8, in the order of the feature number. */
    List<FeatureInfo> features;
}
