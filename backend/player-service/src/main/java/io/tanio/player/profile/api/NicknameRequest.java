package io.tanio.player.profile.api;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** The rules of a nickname are in the class Nickname; here only what keeps the request small. */
@Getter
@Setter
class NicknameRequest {

    @Schema(example = "TankHero")
    @NotNull
    @Size(max = 64)
    private String nickname;
}
