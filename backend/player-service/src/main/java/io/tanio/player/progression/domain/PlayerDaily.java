package io.tanio.player.progression.domain;

import java.io.Serializable;
import java.time.LocalDate;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Counters of one player on one game day, for the daily limits. No row = nothing yet. */
@Entity
@Table(name = "player_daily")
@IdClass(PlayerDaily.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerDaily {

    @Id
    private Long accountId;
    @Id
    private LocalDate gameDay;
    /** Blue gems from the arena. */
    private Integer pickupBlue;
    /** Exp boxes bought. */
    private Integer expBoxes;

    public static PlayerDaily start(Long accountId, LocalDate gameDay) {
        PlayerDaily result = new PlayerDaily();
        result.accountId = accountId;
        result.gameDay = gameDay;
        result.pickupBlue = 0;
        result.expBoxes = 0;
        return result;
    }

    /** Blue gems of arena gems on this game day, for the daily limit. */
    public void addPickupBlue(int blue) {
        pickupBlue += blue;
    }

    public void addExpBoxes(int count) {
        expBoxes += count;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private Long accountId;
        private LocalDate gameDay;
    }
}
