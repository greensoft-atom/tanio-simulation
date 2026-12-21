package io.tanio.player.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.player.wallet.domain.Currency;
import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class ChangeGemsRequest extends ReasonRequest {

    @NotNull
    private Currency currency;

    /** The limit is only against typing mistakes. */
    @Schema(description = "+ gives, - takes", example = "500")
    @NotNull
    @Min(value = -1_000_000, message = "at least -1000000")
    @Max(value = 1_000_000, message = "at most 1000000")
    private Long amount;

    @Schema(hidden = true)
    @AssertTrue(message = "not 0")
    boolean isAmountUseful() {
        return amount == null || amount != 0;
    }
}
