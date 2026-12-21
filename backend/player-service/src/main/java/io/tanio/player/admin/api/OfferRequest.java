package io.tanio.player.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.player.shop.application.OfferInfo;
import java.time.Instant;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** A complete offer. What is missing has the value written here. All other rules are in the domain class Catalog. */
@Getter
@Setter
class OfferRequest extends ReasonRequest {

    @Schema(example = "141")
    @NotNull
    private Long itemId;
    private int quantity = 1;
    @Schema(description = "The price that is really paid. Empty = not sold for blue gems", example = "80")
    private Long priceBlue;
    @Schema(example = "8")
    private Long priceRed;
    @Schema(description = "Only the label, for example 20 for \"-20 %\"")
    private int discountPct;
    @Schema(description = "Empty = at once")
    private Instant startsAt;
    @Schema(description = "Empty = for ever")
    private Instant endsAt;
    @Schema(description = "How often one player can buy it. Empty = no limit")
    private Integer limitPerAccount;
    @Schema(description = "Small numbers come first")
    private int sort;
    private boolean enabled = true;

    OfferInfo toOffer() {
        return OfferInfo.builder()
                .itemId(itemId).quantity(quantity).priceBlue(priceBlue).priceRed(priceRed).discountPct(discountPct)
                .startsAt(startsAt).endsAt(endsAt).limitPerAccount(limitPerAccount).sort(sort).enabled(enabled)
                .build();
    }
}
