package io.tanio.player.profile.api;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class BirthdayRequest {

    @Schema(example = "7")
    @NotNull
    @Min(1)
    @Max(12)
    private Integer month;

    @Schema(example = "21")
    @NotNull
    @Min(1)
    @Max(31)
    private Integer day;
}
