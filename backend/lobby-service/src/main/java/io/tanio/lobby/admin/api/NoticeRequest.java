package io.tanio.lobby.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class NoticeRequest extends ReasonRequest {

    @Schema(example = "The servers restart in 10 minutes.")
    @NotBlank
    @Size(max = 300)
    private String text;
}
