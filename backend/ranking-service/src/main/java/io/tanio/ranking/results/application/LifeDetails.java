package io.tanio.ranking.results.application;

import io.tanio.ranking.results.domain.LifeRecord;
import java.time.Instant;
import lombok.Value;

/** One life for the admin: also where it was played, the exp it earned, the killer and when it arrived. */
@Value
public class LifeDetails {
    String lifeId;
    String mode;
    int node;
    String roomId;
    Instant startedAt;
    Instant endedAt;
    long score;
    long earned;
    int maxLevel;
    int kills;
    int botKills;
    int shapes;
    int gems;
    int activeSeconds;
    String endReason;
    Long killerAccountId;
    /** The match of a final life (MATCH_END): GET /admin/ranking/matches/{matchId}; else null. */
    String matchId;
    /** Later than endedAt if the result waited in the spool of the game-server. */
    Instant receivedAt;

    static LifeDetails of(LifeRecord r) {
        return new LifeDetails(r.getLifeId().toString(), r.getMode(), r.getNode(), r.getRoomId(), r.getStartedAt(), r.getEndedAt(),
                r.getScore(), r.getEarned(), r.getMaxLevel(), r.getKills(), r.getBotKills(), r.getShapes(), r.getGems(),
                r.getActiveSeconds(), r.getEndReason(), r.getKillerAccountId(), r.getMatchId() == null ? null : r.getMatchId().toString(),
                r.getReceivedAt());
    }
}
