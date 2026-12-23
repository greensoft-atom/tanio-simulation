package io.tanio.lobby.contest.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.io.Serializable;
import java.time.Instant;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * The prize of one placed guild (D184): blue gems for its treasury (0 or more) and the reward box for the players who took part
 * (or none). Written with the change to CLOSING; paid once, which paid_at marks, also for a guild that is gone (it gets nothing).
 */
@Entity
@Table(name = "contest_prize")
@IdClass(ContestPrize.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContestPrize extends AssignedIdEntity<ContestPrize.Key> {

    @Id
    private Long contestId;
    @Id
    private Long guildId;
    private Integer place;
    private long treasuryBlue;
    /** A reward (liveops.md §3), or null for no box. */
    @Column(columnDefinition = "json")
    private String boxReward;
    private Instant paidAt;

    public static ContestPrize of(long contestId, long guildId, int place, long treasuryBlue, String boxReward) {
        ContestPrize p = new ContestPrize();
        p.contestId = contestId;
        p.guildId = guildId;
        p.place = place;
        p.treasuryBlue = treasuryBlue;
        p.boxReward = boxReward;
        return p;
    }

    public void paid(Instant now) {
        paidAt = now;
    }

    /** The guild is gone: it gets nothing, and the row says so. */
    public void paidNothing(Instant now) {
        treasuryBlue = 0;
        boxReward = null;
        paidAt = now;
    }

    @Override
    public Key getId() {
        return new Key(contestId, guildId);
    }

    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long contestId;
        private Long guildId;
    }
}
