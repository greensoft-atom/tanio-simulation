package io.tanio.lobby.guild.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.lobby.guild.domain.JoinPolicy;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** A new guild (guild.md §1). The rules of name and tag are checked by the service (GUILD_NAME_INVALID). */
@Getter
@Setter
class NewGuildRequest {

    @Schema(example = "Tank Lords")
    @NotNull
    private String name;

    @Schema(example = "TL")
    @NotNull
    private String tag;

    @Schema(description = "OPEN, REQUEST (the default) or CLOSED")
    private JoinPolicy joinPolicy = JoinPolicy.REQUEST;
}
