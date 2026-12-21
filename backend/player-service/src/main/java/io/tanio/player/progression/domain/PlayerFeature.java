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

/** Level of one of the 8 cannon features of a player. No row = level 0. */
@Entity
@Table(name = "player_feature")
@IdClass(PlayerFeature.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerFeature {

    @Id
    private Long accountId;
    @Id
    private Integer feature;
    private Integer level;

    public static PlayerFeature level0(Long accountId, int feature) {
        PlayerFeature result = new PlayerFeature();
        result.accountId = accountId;
        result.feature = feature;
        result.level = 0;
        return result;
    }

    public void levelUp() {
        level++;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private Long accountId;
        private Integer feature;
    }
}
