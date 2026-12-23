package io.tanio.lobby.admin.api;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.lobby.contest.application.ContestForm;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * A change of a contest that hasn't ended; what is missing stays (guild-battles.md §5). A published contest changes only its name and
 * prizes; a draft also its rules, level and window.
 */
@Getter
@Setter
class ContestChangeRequest extends ReasonRequest {

    @Schema(description = "{\"en\": \"...\", \"ko\": \"...\"}: English needed, 1 to 60 characters each",
            example = "{\"en\": \"Season S1\", \"ko\": \"시즌 S1\"}")
    private JsonNode name;

    @Schema(description = "places (blue gems by place, at most 100), tiers (a season: BRONZE … DIAMOND), box (a reward), boxDays (1-60)",
            example = "{\"places\": [10000, 7000, 5000], \"tiers\": {\"GOLD\": 1500}, \"boxDays\": 14}")
    private JsonNode prizes;

    @Schema(description = "A points event: modes (TEAMS2, TEAMS4, TAG, DOMINATION), perKill, perWin, perThousandScore (0-10000 each),"
            + " topMembers (1-50, 10)", example = "{\"modes\": [\"DOMINATION\"], \"perKill\": 10, \"perWin\": 50, \"topMembers\": 10}")
    private JsonNode rules;

    @Schema(description = "The lowest guild level that counts, 1-20", example = "1")
    private Integer minGuildLevel;

    @Schema(description = "The window: results of matches that end inside it count; at most 14 days", example = "2027-01-08T18:00:00Z")
    private Instant startsAt;

    @Schema(example = "2027-01-10T22:00:00Z")
    private Instant endsAt;

    ContestForm form() {
        return new ContestForm(name, rules, prizes, minGuildLevel, startsAt, endsAt);
    }
}
