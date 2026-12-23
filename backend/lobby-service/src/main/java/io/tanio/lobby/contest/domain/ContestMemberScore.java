package io.tanio.lobby.contest.domain;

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

/**
 * A player's points in a points event (guild-battles.md §5.2, D185), for the guild of its first points: results for another guild
 * don't count, so nobody carries points from guild to guild. Written by {@link ContestMemberScoreRepository#add} only.
 */
@Entity
@Table(name = "contest_member_score")
@IdClass(ContestMemberScore.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContestMemberScore {

    @Id
    private Long contestId;
    @Id
    private Long accountId;
    private long guildId;
    private long points;

    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long contestId;
        private Long accountId;
    }
}
