package io.tanio.player.shop.application;

import io.tanio.common.data.Json;
import io.tanio.common.error.ApiException;
import io.tanio.common.gamedata.TankClasses;
import io.tanio.player.shop.domain.Catalog;
import io.tanio.player.shop.domain.ItemDefRepository;
import io.tanio.player.shop.domain.ShopOffer;
import io.tanio.player.shop.domain.ShopOfferRepository;
import java.util.Collections;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Changing the offers of the shop. Items are changed in the table item_def, because a new one also needs work in the client. */
@Service
@RequiredArgsConstructor
public class OfferService {

    private final ShopOfferRepository offers;
    private final ItemDefRepository items;
    private final CatalogCache catalog;
    private final TankClasses tankClasses;
    private final Json json;

    /** Items and all offers, also those that aren't on sale. Read from the tables, not from memory. */
    public CatalogInfo all() {
        Catalog all = new Catalog(items.findAll(), offers.findAll(), tankClasses, json);
        return CatalogInfo.of(all, all.offers());
    }

    public OfferInfo get(Long id) {
        return OfferInfo.of(find(id));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public OfferInfo create(OfferInfo wanted) {
        return save(ShopOffer.of(wanted.getItemId()), wanted);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public OfferInfo change(Long id, OfferInfo wanted) {
        ShopOffer offer = find(id);
        if (!offer.getItemDefId().equals(wanted.getItemId())) {
            throw invalid("Offer " + id + " is for item " + offer.getItemDefId() + ". For another item make a new offer");
        }
        return save(offer, wanted);
    }

    /** Call it after the transaction. The other instances see the change after at most 60 seconds. */
    public void readAgain() {
        catalog.readAgain();
    }

    private OfferInfo save(ShopOffer offer, OfferInfo wanted) {
        Catalog itemsOnly = new Catalog(items.findAll(), Collections.emptyList(), tankClasses, json);
        offer.sell(wanted.getQuantity(), wanted.getLimitPerAccount());
        offer.price(wanted.getPriceBlue(), wanted.getPriceRed(), wanted.getDiscountPct());
        offer.show(wanted.isEnabled(), wanted.getStartsAt(), wanted.getEndsAt(), wanted.getSort());
        try {
            itemsOnly.check(offer);
        } catch (IllegalStateException e) {
            throw invalid(e.getMessage());
        }
        return OfferInfo.of(offers.save(offer));
    }

    private ShopOffer find(Long id) {
        return offers.findById(id).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "SHOP_OFFER_NOT_FOUND", "There's no offer with this id"));
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "SHOP_OFFER_INVALID", message);
    }
}
