package io.tanio.player.shop.application;

import io.tanio.player.shop.domain.Purchase;
import io.tanio.player.wallet.domain.Currency;
import java.time.Instant;
import lombok.Value;

/** One purchase, read-only, for the admin pages. */
@Value
public class PurchaseInfo {
    Long id;
    Long offerId;
    Long itemId;
    String itemCode;
    int quantity;
    Currency currency;
    long price;
    Instant createdAt;

    static PurchaseInfo of(Purchase p, String itemCode) {
        return new PurchaseInfo(p.getId(), p.getOfferId(), p.getItemDefId(), itemCode, p.getQuantity(), p.getCurrency(), p.getPrice(), p.getCreatedAt());
    }
}
