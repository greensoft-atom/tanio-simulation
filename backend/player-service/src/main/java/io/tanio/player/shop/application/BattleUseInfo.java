package io.tanio.player.shop.application;

import io.tanio.player.shop.domain.InventoryTx;
import java.time.Instant;
import lombok.Value;

/** What one life took out of the inventory, read-only, for the admin pages. */
@Value
public class BattleUseInfo {
    Long id;
    String lifeId;
    Long itemId;
    String itemCode;
    /** Uses in the life: taken + missing. */
    int used;
    int taken;
    /** Used, but no longer owned (D143). */
    int missing;
    int quantityAfter;
    Instant createdAt;

    static BattleUseInfo of(InventoryTx t, String itemCode) {
        return new BattleUseInfo(t.getId(), t.getRefId(), t.getItemDefId(), itemCode, t.getMissing() - t.getDelta(), -t.getDelta(),
                t.getMissing(), t.getQuantityAfter(), t.getCreatedAt());
    }
}
