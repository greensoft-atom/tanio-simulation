package io.tanio.player.progression.domain;

import java.io.Serializable;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A tank class that the player chose or bought. The 5 free classes aren't stored. */
@Entity
@Table(name = "player_tank_class")
@IdClass(PlayerTankClass.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerTankClass {

    @Id
    private Long accountId;
    @Id
    private String classCode;
    @Enumerated(EnumType.STRING)
    private UnlockSource source;
    private Instant unlockedAt;

    public static PlayerTankClass unlock(Long accountId, String classCode, UnlockSource source, Instant now) {
        PlayerTankClass result = new PlayerTankClass();
        result.accountId = accountId;
        result.classCode = classCode;
        result.source = source;
        result.unlockedAt = now;
        return result;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private Long accountId;
        private String classCode;
    }
}
