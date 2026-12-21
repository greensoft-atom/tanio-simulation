package io.tanio.player.wallet.api;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class ConvertRequest {

    @Schema(example = "50")
    @NotNull
    @Min(value = 1, message = "at least 1")
    @Max(value = 1_000_000, message = "at most 1000000")
    private Long redAmount;

    @Schema(description = "What the player saw: redAmount x bluePerRed", example = "500")
    @NotNull
    private Long expectedBlue;
}
