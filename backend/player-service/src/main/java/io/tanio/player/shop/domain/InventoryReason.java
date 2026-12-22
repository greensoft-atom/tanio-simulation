package io.tanio.player.shop.domain;

/** Why items left the inventory, in inventory_tx. What the reference is: docs/backend/database-schema.md, inventory_tx. */
public enum InventoryReason {
    /** Used in a battle; the reference is the life id. */
    BATTLE_USE
}
