package io.tanio.player.shop.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.player.wallet.domain.Currency;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class PurchaseRequest {

    @Schema(example = "140")
    @NotNull
    private Long offerId;

    @NotNull
    private Currency currency;

    @Schema(description = "The price that the player saw", example = "20")
    @NotNull
    private Long expectedPrice;
}
