package io.tanio.lobby.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import lombok.Getter;
import lombok.Setter;

/** A new name or tag (or both) instead of a bad one; what is missing stays. The rules of guild.md §1 apply. */
@Getter
@Setter
class GuildRenameRequest extends ReasonRequest {

    @Schema(example = "Guild 1042")
    private String name;

    @Schema(example = "G42")
    private String tag;
}
