package io.tanio.lobby.guild.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.lobby.guild.domain.GuildRole;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class RoleRequest {

    @Schema(description = "VICE or MEMBER")
    @NotNull
    private GuildRole role;
}
