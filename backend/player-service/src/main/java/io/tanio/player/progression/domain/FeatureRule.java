package io.tanio.player.progression.domain;

import java.io.Serializable;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One level of one cannon feature: what it needs and what it gives. */
@Entity
@Table(name = "feature_rule")
@IdClass(FeatureRule.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class FeatureRule {

    @Id
    private Integer feature;
    @Id
    private Integer level;
    /** The player grade that opens this level. */
    private Integer requiredGrade;
    private Long priceBlue;
    private Long priceRed;
    /** The whole bonus at this level, not only the step from the level before. */
    private Integer bonusPct;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private Integer feature;
        private Integer level;
    }
}
