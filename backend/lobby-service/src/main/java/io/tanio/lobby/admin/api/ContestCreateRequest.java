package io.tanio.lobby.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * A new contest, a draft (guild-battles.md §5.2, §5.3): a points event needs name, rules, startsAt and endsAt; a tournament name, rules,
 * maxGuilds, the registration and startsAt. The prizes and the level have defaults.
 */
@Getter
@Setter
class ContestCreateRequest extends ContestChangeRequest {

    @Schema(description = "POINTS or TOURNAMENT (the lobby makes the SEASON contest itself)", example = "POINTS")
    @NotNull
    private String type;
}
