package io.tanio.player.shop.application;

import io.tanio.player.shop.domain.InventoryItem;
import lombok.Value;

/** An item in the inventory of a player, read-only. */
@Value
public class OwnedItem {
    Long itemId;
    /** 1 for a look. */
    int quantity;

    static OwnedItem of(InventoryItem row) {
        return new OwnedItem(row.getItemDefId(), row.getQuantity());
    }
}
