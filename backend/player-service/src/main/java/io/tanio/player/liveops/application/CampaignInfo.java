package io.tanio.player.liveops.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.Json;
import io.tanio.common.gamedata.Reward;
import io.tanio.player.liveops.domain.CampaignKind;
import io.tanio.player.liveops.domain.RewardCampaign;
import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;
import lombok.Builder;
import lombok.Value;

/** A gift campaign, for the admin. */
@Value
@Builder
public class CampaignInfo {
    Long id;
    CampaignKind kind;
    Map<String, String> name;
    Instant startsAt;
    Instant endsAt;
    /** The format of Reward without the parts that are 0, so a GET answer can be sent back with PUT. */
    JsonNode reward;
    int minLevel;
    Instant registeredBefore;
    boolean enabled;

    static CampaignInfo of(RewardCampaign campaign, Json json) {
        return CampaignInfo.builder().id(campaign.getId()).kind(campaign.getKind()).name(texts(json, campaign.getName()))
                .startsAt(campaign.getStartsAt()).endsAt(campaign.getEndsAt()).reward(Reward.read(json.tree(campaign.getReward())).toJson())
                .minLevel(campaign.getMinLevel()).registeredBefore(campaign.getRegisteredBefore()).enabled(campaign.getEnabled())
                .build();
    }

    /** A JSON column with a text per language. */
    @SuppressWarnings("unchecked")
    static Map<String, String> texts(Json json, String column) {
        return new TreeMap<String, String>(json.read(column, Map.class));
    }
}
