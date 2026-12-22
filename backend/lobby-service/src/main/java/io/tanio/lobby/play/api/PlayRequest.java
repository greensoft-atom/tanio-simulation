package io.tanio.lobby.play.api;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class PlayRequest {

    @Schema(example = "FFA")
    @NotBlank
    @Size(max = 20)
    private String mode;

    /** The version of the game data in the client (GET /config): only nodes with the same version are chosen. */
    @Schema(example = "1")
    @NotNull
    @Min(1)
    private Integer gameDataVersion;
}
