package io.tanio.ranking.results.application;

import io.tanio.ranking.results.domain.LifeRecord;
import java.time.Instant;
import lombok.Value;

/** One life for the player: GET /me/matches (ranking.md §8). */
@Value
public class LifeInfo {
    String lifeId;
    String mode;
    Instant startedAt;
    Instant endedAt;
    long score;
    int maxLevel;
    int kills;
    int botKills;
    int shapes;
    int gems;
    int activeSeconds;
    String endReason;

    static LifeInfo of(LifeRecord r) {
        return new LifeInfo(r.getLifeId().toString(), r.getMode(), r.getStartedAt(), r.getEndedAt(), r.getScore(), r.getMaxLevel(),
                r.getKills(), r.getBotKills(), r.getShapes(), r.getGems(), r.getActiveSeconds(), r.getEndReason());
    }
}
