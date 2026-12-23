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
 * prizes; a draft also its rules, level and window, and a tournament's draft its size and registration.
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
            + " topMembers (1-50, 10). A tournament: playersPerSide (5 or 10), ruleSet (KILLS or DOMINATION, KILLS), statPolicy (EQUAL"
            + " or NORMAL, EQUAL)", example = "{\"modes\": [\"DOMINATION\"], \"perKill\": 10, \"perWin\": 50, \"topMembers\": 10}")
    private JsonNode rules;

    @Schema(description = "The lowest guild level that counts, 1-20", example = "1")
    private Integer minGuildLevel;

    @Schema(description = "A points event: the window, results of matches that end inside it count, at most 14 days. A tournament:"
            + " its first round; its end follows from the start and size", example = "2027-01-08T18:00:00Z")
    private Instant startsAt;

    @Schema(description = "A points event", example = "2027-01-10T22:00:00Z")
    private Instant endsAt;

    @Schema(description = "A tournament: 8, 16 or 32 places", example = "16")
    private Integer maxGuilds;

    @Schema(description = "A tournament: registration from … to …, it closes at least 30 min before the start",
            example = "2027-01-06T00:00:00Z")
    private Instant registrationOpensAt;

    @Schema(example = "2027-01-08T17:00:00Z")
    private Instant registrationClosesAt;

    ContestForm form() {
        return new ContestForm(name, rules, prizes, minGuildLevel, startsAt, endsAt, maxGuilds, registrationOpensAt, registrationClosesAt);
    }
}
