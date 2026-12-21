package io.tanio.player.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class ChangeItemsRequest extends ReasonRequest {

    @Schema(example = "141")
    @NotNull
    private Long itemId;

    /** The limit is only against typing mistakes. */
    @Schema(description = "+ gives, - takes. Looks and tank classes: 1 or -1", example = "5")
    @NotNull
    @Min(value = -1000, message = "at least -1000")
    @Max(value = 1000, message = "at most 1000")
    private Integer quantity;

    @Schema(hidden = true)
    @AssertTrue(message = "not 0")
    boolean isQuantityUseful() {
        return quantity == null || quantity != 0;
    }
}
