package io.tanio.player.shop.application;

import io.tanio.player.shop.domain.ShopOffer;
import java.time.Instant;
import lombok.Builder;
import lombok.Value;

/** One offer of the shop, read-only. */
@Value
@Builder
public class OfferInfo {
    Long id;
    Long itemId;
    int quantity;
    /** The price that is really paid. Empty = not sold for blue gems. */
    Long priceBlue;
    Long priceRed;
    /** Only for the label "-20 %". */
    int discountPct;
    Instant startsAt;
    Instant endsAt;
    Integer limitPerAccount;
    int sort;
    boolean enabled;

    static OfferInfo of(ShopOffer offer) {
        return builder()
                .id(offer.getId()).itemId(offer.getItemDefId()).quantity(offer.getQuantity())
                .priceBlue(offer.getPriceBlue()).priceRed(offer.getPriceRed()).discountPct(offer.getDiscountPct())
                .startsAt(offer.getStartsAt()).endsAt(offer.getEndsAt()).limitPerAccount(offer.getLimitPerAccount())
                .sort(offer.getSort()).enabled(offer.getEnabled())
                .build();
    }
}
