package io.tanio.player.progression.application;

import io.tanio.player.progression.domain.FeatureRule;
import lombok.Value;

/** One cannon feature of a player, read-only. */
@Value
public class FeatureInfo {
    /** 0 Max Health, 1 Health Regen, 2 Body Damage, 3 Bullet Speed, 4 Bullet Damage, 5 Reload, 6 Movement Speed, 7 Penetration. */
    int feature;
    int level;
    int bonusPct;
    /** Empty = the highest level is reached. */
    NextLevel next;

    @Value
    public static class NextLevel {
        int level;
        int requiredGrade;
        long priceBlue;
        long priceRed;
        int bonusPct;

        static NextLevel of(FeatureRule r) {
            return new NextLevel(r.getLevel(), r.getRequiredGrade(), r.getPriceBlue(), r.getPriceRed(), r.getBonusPct());
        }
    }
}
