package io.tanio.player.liveops.application;

import io.tanio.common.gamedata.Reward;
import io.tanio.player.liveops.domain.BoxSource;
import io.tanio.player.liveops.domain.RewardBox;
import java.time.Instant;
import java.util.Map;
import lombok.Value;

/** A reward box. The client shows its contents; name is the campaign's name per language, else empty. */
@Value
public class BoxInfo {
    Long id;
    BoxSource source;
    String sourceRef;
    Reward reward;
    Map<String, String> name;
    Instant availableFrom;
    Instant expiresAt;
    Instant claimedAt;
    Instant createdAt;

    static BoxInfo of(RewardBox box, Reward reward, Map<String, String> name) {
        return new BoxInfo(box.getId(), box.getSource(), box.getSourceRef(), reward, name, box.getAvailableFrom(), box.getExpiresAt(),
                box.getClaimedAt(), box.getCreatedAt());
    }
}
