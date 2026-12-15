package io.tanio.player.progression.domain;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One player level: what is needed for the next level and what the player gets when reaching this one. */
@Entity
@Table(name = "player_level_rule")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class PlayerLevelRule {

    @Id
    private Integer level;
    private Integer grade;
    private Long expToNext;
    private Integer featurePoints;
    private Integer classChoices;
    @Column(columnDefinition = "json")
    private String extraCondition;
    @Column(columnDefinition = "json")
    private String reward;
}
