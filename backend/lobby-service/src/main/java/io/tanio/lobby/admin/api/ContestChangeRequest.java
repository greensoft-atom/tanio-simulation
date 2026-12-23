package io.tanio.lobby.admin.api;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import lombok.Getter;
import lombok.Setter;

/** A new name or new prizes (or both) of a contest that hasn't ended; what is missing stays (guild-battles.md §5). */
@Getter
@Setter
class ContestChangeRequest extends ReasonRequest {

    @Schema(description = "{\"en\": \"...\", \"ko\": \"...\"}: English needed, 1 to 60 characters each",
            example = "{\"en\": \"Season S1\", \"ko\": \"시즌 S1\"}")
    private JsonNode name;

    @Schema(description = "places (blue gems by place, at most 100), tiers (a season: BRONZE … DIAMOND), box (a reward), boxDays (1-60)",
            example = "{\"places\": [10000, 7000, 5000], \"tiers\": {\"GOLD\": 1500}, \"boxDays\": 14}")
    private JsonNode prizes;
}
