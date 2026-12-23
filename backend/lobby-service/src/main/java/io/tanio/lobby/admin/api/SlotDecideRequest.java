package io.tanio.lobby.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** An admin decides a slot of a tournament's bracket (D186): one of its two guilds goes on. */
@Getter
@Setter
class SlotDecideRequest extends ReasonRequest {

    @Schema(description = "One of the slot's two guilds", example = "42")
    @NotNull
    private Long winnerGuildId;
}
