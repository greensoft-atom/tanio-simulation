package io.tanio.ranking.stats.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.io.Serializable;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** The totals of one player in one mode (ranking.md §4). Written only with the sums of the repository. */
@Entity
@Table(name = "player_stats")
@IdClass(PlayerStats.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerStats extends AssignedIdEntity<PlayerStats.Key> {

    @Id
    private Long accountId;
    @Id
    private String mode;
    /** Lives. */
    private long games;
    /** Match modes (Phase 4). */
    private long wins;
    /** Without bots. */
    private long kills;
    private long deaths;
    private long bestScore;
    private long playSeconds;

    @Override
    public Key getId() {
        return new Key(accountId, mode);
    }

    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long accountId;
        private String mode;
    }
}
