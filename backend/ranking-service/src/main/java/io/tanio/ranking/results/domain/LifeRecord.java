package io.tanio.ranking.results.domain;

import io.tanio.common.data.AssignedIdEntity;
import io.tanio.game.result.LifeResult;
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

/** One life of one player as the game-server sent it (table life_result, ranking.md §3). Never changed; kept 35 days. */
@Entity
@Table(name = "life_result")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LifeRecord extends AssignedIdEntity<UUID> {

    @Id
    @Type(type = "uuid-binary")
    private UUID lifeId;
    private Long accountId;
    private Long guildId;
    @Type(type = "uuid-binary")
    private UUID matchId;
    private String mode;
    private int node;
    private String roomId;
    private Instant startedAt;
    private Instant endedAt;
    private long score;
    private long earned;
    @Column(name = "battle_level")
    private int maxLevel;
    private int kills;
    private int botKills;
    private int shapes;
    private int gems;
    private int activeSeconds;
    @Column(columnDefinition = "json")
    private String itemsUsed;
    private String endReason;
    private Long killerAccountId;
    private Instant receivedAt;

    /**
     * @param result    checked with {@link LifeResult#problem}
     * @param itemsUsed the items of the result as JSON, null if none
     */
    public static LifeRecord of(LifeResult result, Instant receivedAt, String itemsUsed) {
        LifeRecord r = new LifeRecord();
        r.lifeId = result.getLifeId();
        r.accountId = result.getAccountId();
        r.mode = result.getMode();
        r.node = result.getNode();
        r.roomId = result.getRoomId();
        r.startedAt = result.getStartedAt();
        r.endedAt = result.getEndedAt();
        r.score = result.getScore();
        r.earned = result.getEarned();
        r.maxLevel = result.getMaxLevel();
        r.kills = result.getKills();
        r.botKills = result.getBotKills();
        r.shapes = result.getShapes();
        r.gems = result.getGems();
        r.activeSeconds = result.getActiveSeconds();
        r.endReason = result.getEndReason();
        r.killerAccountId = result.getKillerAccountId();
        r.guildId = result.getGuildId();
        r.matchId = result.getMatch() == null ? null : result.getMatch().getMatchId();
        r.itemsUsed = itemsUsed;
        r.receivedAt = receivedAt;
        return r;
    }

    @Override
    public UUID getId() {
        return lifeId;
    }
}
