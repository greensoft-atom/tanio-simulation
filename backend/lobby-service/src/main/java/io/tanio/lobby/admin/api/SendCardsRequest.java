package io.tanio.lobby.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import lombok.Getter;
import lombok.Setter;

/** POST /admin/lobby/guilds/send-cards (guild.md §9, D173). */
@Getter
@Setter
class SendCardsRequest extends ReasonRequest {
    @Schema(description = "Also every player who left a guild since step 4f: many events; for a repair after a rollback of the lobby"
            + " or a restored database of player-service or ranking")
    private boolean leavers;
}
