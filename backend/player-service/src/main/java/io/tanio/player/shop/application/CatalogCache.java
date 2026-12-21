package io.tanio.player.shop.application;

import io.tanio.common.data.Cached;
import io.tanio.common.data.Json;
import io.tanio.common.gamedata.TankClasses;
import io.tanio.player.shop.domain.Catalog;
import io.tanio.player.shop.domain.ItemDefRepository;
import io.tanio.player.shop.domain.ShopOfferRepository;
import java.time.Clock;
import org.springframework.stereotype.Component;

/** Keeps all items and offers in memory. A change in the database is seen after at most 60 seconds. */
@Component
class CatalogCache {

    private final Cached<Catalog> catalog;

    CatalogCache(ItemDefRepository items, ShopOfferRepository offers, TankClasses tankClasses, Json json, Clock clock) {
        catalog = new Cached<>("item_def and shop_offer", clock,
                () -> new Catalog(items.findAll(), offers.findAll(), tankClasses, json));
    }

    Catalog get() {
        return catalog.get();
    }

    void readAgain() {
        catalog.readAgain();
    }
}
