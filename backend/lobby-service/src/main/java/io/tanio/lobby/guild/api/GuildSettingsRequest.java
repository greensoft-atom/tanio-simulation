package io.tanio.lobby.guild.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.lobby.guild.domain.JoinPolicy;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

/** PATCH /social/guild: what is missing stays as it is. */
@Getter
@Setter
class GuildSettingsRequest {

    @Schema(description = "OPEN, REQUEST or CLOSED")
    private JoinPolicy joinPolicy;

    @Schema(description = "the lowest player level for a request or an OPEN join; invites don't need it", example = "10")
    @Min(1)
    @Max(100)
    private Integer minLevelToJoin;
}
