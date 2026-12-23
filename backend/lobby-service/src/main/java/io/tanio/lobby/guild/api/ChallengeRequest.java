package io.tanio.lobby.guild.api;

import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** A challenge to another guild: 5 or 10 players per side. */
@Getter
@Setter
class ChallengeRequest {

    @NotNull
    private Long guildId;
    @NotNull
    private Integer playersPerSide;
}
