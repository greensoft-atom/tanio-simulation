package io.tanio.player.shop.domain;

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

/** Items that a battle took out of the inventory (D143). Rows are only added, never changed. */
@Entity
@Table(name = "inventory_tx")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InventoryTx {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    private Long itemDefId;
    /** Minus what was taken. */
    private Integer delta;
    /** Used, but no longer owned: a new visit started before the results of the last one arrived. */
    private Integer missing;
    private Integer quantityAfter;
    @Enumerated(EnumType.STRING)
    private InventoryReason reason;
    private String refId;
    private Instant createdAt;

    /** @param row with the new quantity */
    public static InventoryTx of(InventoryItem row, int taken, int missing, InventoryReason reason, String refId, Instant now) {
        InventoryTx tx = new InventoryTx();
        tx.accountId = row.getAccountId();
        tx.itemDefId = row.getItemDefId();
        tx.delta = -taken;
        tx.missing = missing;
        tx.quantityAfter = row.getQuantity();
        tx.reason = reason;
        tx.refId = refId;
        tx.createdAt = now;
        return tx;
    }
}
