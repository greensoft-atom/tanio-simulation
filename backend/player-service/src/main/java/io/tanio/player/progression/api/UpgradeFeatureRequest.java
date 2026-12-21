package io.tanio.player.progression.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.player.wallet.domain.Currency;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class UpgradeFeatureRequest {

    @NotNull
    private Currency currency;

    @Schema(description = "The price that the player saw", example = "100")
    @NotNull
    private Long expectedPrice;
}
