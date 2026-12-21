package io.tanio.player.shop.domain;

import io.tanio.player.wallet.domain.Currency;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** An item on sale: how many, for which price, when, how often. The rules for it are in {@link Catalog#check}. */
@Entity
@Table(name = "shop_offer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShopOffer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** Fixed. For another item an admin makes a new offer. */
    private Long itemDefId;
    private Integer quantity;
    /** The price that is really paid. Empty = not for this currency. */
    private Long priceBlue;
    private Long priceRed;
    /** Only the text "-20 %" on the button. */
    private Integer discountPct;
    private Instant startsAt;
    private Instant endsAt;
    private Integer limitPerAccount;
    private Integer sort;
    private Boolean enabled;

    public static ShopOffer of(Long itemDefId) {
        ShopOffer offer = new ShopOffer();
        offer.itemDefId = itemDefId;
        return offer;
    }

    public void sell(int newQuantity, Integer newLimitPerAccount) {
        quantity = newQuantity;
        limitPerAccount = newLimitPerAccount;
    }

    public void price(Long blue, Long red, int newDiscountPct) {
        priceBlue = blue;
        priceRed = red;
        discountPct = newDiscountPct;
    }

    public void show(boolean newEnabled, Instant from, Instant until, int newSort) {
        enabled = newEnabled;
        startsAt = from;
        endsAt = until;
        sort = newSort;
    }

    public boolean isOnSale(Instant now) {
        return enabled && (startsAt == null || !now.isBefore(startsAt)) && (endsAt == null || now.isBefore(endsAt));
    }

    /** @return null = not sold for this currency */
    public Long priceIn(Currency currency) {
        return currency == Currency.BLUE ? priceBlue : priceRed;
    }
}
