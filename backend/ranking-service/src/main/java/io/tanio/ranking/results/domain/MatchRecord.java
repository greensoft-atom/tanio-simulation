package io.tanio.ranking.results.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.time.Instant;
import java.util.UUID;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Type;

/**
 * One match (table match_result, ranking.md §11, D171). Written once, by the first final life of the match that arrives
 * ({@link MatchRecordRepository#insertOnce}); never changed; kept 35 days, its participants with it.
 */
@Entity
@Table(name = "match_result")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MatchRecord extends AssignedIdEntity<UUID> {

    @Id
    @Type(type = "uuid-binary")
    private UUID matchId;
    private String mode;
    private Long guildMatchId;
    private int node;
    private String roomId;
    private Instant startedAt;
    private Instant endedAt;
    /** null: a draw, or no winner. */
    @Column(name = "winner_team")
    private Integer winner;
    private String endReason;
    private boolean counted;
    /** How many final lives the match has; null from a game-server before step 4f. */
    private Integer players;
    private Instant receivedAt;

    @Override
    public UUID getId() {
        return matchId;
    }
}
