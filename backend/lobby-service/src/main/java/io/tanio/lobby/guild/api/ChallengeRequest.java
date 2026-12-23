package io.tanio.lobby.guild.api;

import java.time.Instant;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** A challenge to another guild (D183): 5 or 10 players per side; KILLS or DOMINATION; NORMAL or EQUAL; now or at a time. */
@Getter
@Setter
class ChallengeRequest {

    @NotNull
    private Long guildId;
    @NotNull
    private Integer playersPerSide;
    /** KILLS without one. */
    private String ruleSet;
    /** NORMAL without one. */
    private String statPolicy;
    /** Without one: now. */
    private Instant startsAt;
}
