package io.tanio.player.shop.api;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** From the lobby: the new guild, its fee, and the name and tag to check against the blocked words. */
@Getter
@Setter
class GuildFeeRequest {

    @NotNull
    @Min(1)
    private Long guildId;

    @NotNull
    @Min(1)
    @Max(1_000_000)
    private Long blue;

    @NotNull
    @Size(min = 1, max = 32)
    private String name;

    @NotNull
    @Size(min = 1, max = 8)
    private String tag;
}
