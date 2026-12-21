package io.tanio.player.shop.domain;

import io.tanio.player.wallet.domain.Currency;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** What a player bought, for which price. Never changed and never deleted. */
@Entity
@Table(name = "purchase")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Purchase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    private Long offerId;
    private Long itemDefId;
    private Integer quantity;
    @Enumerated(EnumType.STRING)
    private Currency currency;
    private Long price;
    private Instant createdAt;

    public static Purchase of(Long accountId, ShopOffer offer, Currency currency, Instant now) {
        Purchase purchase = new Purchase();
        purchase.accountId = accountId;
        purchase.offerId = offer.getId();
        purchase.itemDefId = offer.getItemDefId();
        purchase.quantity = offer.getQuantity();
        purchase.currency = currency;
        purchase.price = offer.priceIn(currency);
        purchase.createdAt = now;
        return purchase;
    }
}
