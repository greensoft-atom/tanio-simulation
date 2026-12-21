package io.tanio.player.shop.application;

import io.tanio.player.shop.domain.Catalog;
import io.tanio.player.shop.domain.ShopOffer;
import java.util.List;
import java.util.stream.Collectors;
import lombok.Value;

/** The catalog, read-only. */
@Value
public class CatalogInfo {
    /** All items, also those that aren't sold any more: a player can still own them. */
    List<ItemInfo> items;
    /** In the order of the shop page. For players only the offers on sale, for admins all. */
    List<OfferInfo> offers;

    static CatalogInfo of(Catalog catalog, List<ShopOffer> offers) {
        return new CatalogInfo(catalog.items().stream().map(ItemInfo::of).collect(Collectors.toList()),
                offers.stream().map(OfferInfo::of).collect(Collectors.toList()));
    }
}
