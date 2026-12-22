package io.tanio.player.payment.api;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class OrderRequest {

    @Schema(example = "1")
    @NotNull
    private Long productId;
}
