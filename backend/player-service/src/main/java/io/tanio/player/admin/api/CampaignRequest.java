package io.tanio.player.admin.api;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.player.liveops.application.CampaignService.CampaignChange;
import io.tanio.player.liveops.domain.CampaignKind;
import java.time.Instant;
import java.util.Map;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** A complete campaign. The other rules are in RewardCampaign and CampaignService. */
@Getter
@Setter
class CampaignRequest extends ReasonRequest {

    @NotNull
    private CampaignKind kind;
    @Schema(description = "Per language: en is needed, ko is optional. At most 40 characters", example = "{\"en\": \"Happy New Year\"}")
    private Map<String, String> name;
    @NotNull
    private Instant startsAt;
    @Schema(description = "At most 60 days after startsAt")
    @NotNull
    private Instant endsAt;
    @Schema(description = "Gems, exp and countable items", example = "{\"blue\": 200, \"items\": [{\"code\": \"MINE\", \"qty\": 2}]}")
    @NotNull
    private JsonNode reward;
    @Schema(example = "1")
    @NotNull
    private Integer minLevel;
    @Schema(description = "Only for a compensation: only accounts made before this time. Empty = all")
    private Instant registeredBefore;
    @Schema(description = "Always sent, so a change of the name can't switch a stopped campaign on again")
    @NotNull
    private Boolean enabled;

    CampaignChange toChange() {
        return new CampaignChange(kind, name, startsAt, endsAt, reward, minLevel, registeredBefore, enabled);
    }
}
