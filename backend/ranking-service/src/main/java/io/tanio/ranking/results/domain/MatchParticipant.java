package io.tanio.ranking.results.domain;

import io.tanio.common.data.AssignedIdEntity;
import io.tanio.game.result.LifeResult;
import io.tanio.game.result.MatchPart;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;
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
import org.hibernate.annotations.Type;

/** One player in the room at the end of a match (table match_participant, ranking.md §11): from its final life. Never changed. */
@Entity
@Table(name = "match_participant")
@IdClass(MatchParticipant.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MatchParticipant extends AssignedIdEntity<MatchParticipant.Key> {

    @Id
    @Type(type = "uuid-binary")
    private UUID matchId;
    @Id
    private Long accountId;
    private int team;
    private Long guildId;
    /** null: a draw, or no winner. */
    private Boolean won;
    private boolean qualified;
    private long score;
    private int kills;
    @Column(name = "play_seconds")
    private int seconds;
    private Instant endedAt;
    /** Guild Clash (D178): the place of its side, sides alike share one; null in other modes and after VOID or DRAIN. */
    private Integer place;
    /** Guild Clash: the points of its side. */
    private Integer teamScore;

    /** @param life a final life, checked with {@link LifeResult#problem} */
    public static MatchParticipant of(LifeResult life) {
        MatchPart part = life.getMatch();
        MatchParticipant p = new MatchParticipant();
        p.matchId = part.getMatchId();
        p.accountId = life.getAccountId();
        p.team = part.getTeam();
        p.guildId = life.getGuildId();
        p.won = part.getWon();
        p.qualified = part.getQualified();
        p.score = part.getScore();
        p.kills = part.getKills();
        p.seconds = part.getSeconds();
        p.endedAt = part.getEndedAt();
        p.place = part.getPlace();
        p.teamScore = part.getTeamScore();
        return p;
    }

    @Override
    public Key getId() {
        return new Key(matchId, accountId);
    }

    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private static final long serialVersionUID = 1L;
        private UUID matchId;
        private Long accountId;
    }
}
