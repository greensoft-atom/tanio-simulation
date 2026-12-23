package io.tanio.player.liveops.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.Json;
import io.tanio.common.error.ApiException;
import io.tanio.common.gamedata.Reward;
import io.tanio.player.liveops.domain.CampaignKind;
import io.tanio.player.liveops.domain.RewardBoxRepository;
import io.tanio.player.liveops.domain.RewardCampaign;
import io.tanio.player.liveops.domain.RewardCampaignRepository;
import io.tanio.player.liveops.domain.Texts;
import io.tanio.player.shop.application.RewardService;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Gift campaigns for many players (liveops.md §3). Never deleted, only switched off. */
@Service
@RequiredArgsConstructor
public class CampaignService {

    static final int NAME_LENGTH = 40;

    private final RewardCampaignRepository campaigns;
    private final RewardBoxRepository boxes;
    private final RewardService rewards;
    private final Json json;
    private final Clock clock;

    /** Every campaign, newest first. */
    public List<CampaignInfo> all() {
        return campaigns.findAllByOrderByIdDesc().stream().map(campaign -> CampaignInfo.of(campaign, json)).collect(Collectors.toList());
    }

    public CampaignInfo get(Long id) {
        return CampaignInfo.of(find(id), json);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public CampaignInfo create(CampaignChange wanted) {
        return save(RewardCampaign.of(wanted.getKind()), wanted);
    }

    /** A new end time is written into the campaign's unclaimed boxes too, in the same transaction (D159). */
    @Transactional(propagation = Propagation.MANDATORY)
    public CampaignInfo change(Long id, CampaignChange wanted) {
        RewardCampaign campaign = find(id);
        Instant oldEnd = campaign.getEndsAt();
        CampaignInfo changed = save(campaign, wanted);
        if (!changed.getEndsAt().equals(oldEnd)) {
            boxes.moveEnd(id.toString(), changed.getEndsAt());
        }
        return changed;
    }

    private CampaignInfo save(RewardCampaign campaign, CampaignChange wanted) {
        try {
            Map<String, String> name = Texts.check("name", wanted.getName(), NAME_LENGTH);
            Reward reward = read(wanted.getReward());
            rewards.checkGift(reward);
            campaign.change(wanted.getKind(), name, wanted.getStartsAt(), wanted.getEndsAt(), reward, wanted.getMinLevel(),
                    wanted.getRegisteredBefore(), wanted.isEnabled(), clock.instant(), json);
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CAMPAIGN_INVALID", e.getMessage());
        }
        return CampaignInfo.of(campaigns.save(campaign), json);
    }

    private static Reward read(JsonNode reward) {
        try {
            return Reward.read(reward);
        } catch (IllegalStateException e) {
            throw new IllegalArgumentException("reward: " + e.getMessage());
        }
    }

    private RewardCampaign find(Long id) {
        return campaigns.findById(id).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "CAMPAIGN_NOT_FOUND", "There's no campaign with this id"));
    }

    /** What an admin sends: the complete campaign. */
    @lombok.Value
    public static class CampaignChange {
        CampaignKind kind;
        Map<String, String> name;
        Instant startsAt;
        Instant endsAt;
        JsonNode reward;
        int minLevel;
        Instant registeredBefore;
        boolean enabled;
    }
}
