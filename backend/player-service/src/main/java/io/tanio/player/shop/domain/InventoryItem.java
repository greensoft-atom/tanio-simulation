package io.tanio.player.shop.domain;

import java.io.Serializable;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** How many of one item a player has. Looks are 1 or 0. No row = never had it. */
@Entity
@Table(name = "inventory")
@IdClass(InventoryItem.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InventoryItem {

    @Id
    private Long accountId;
    @Id
    private Long itemDefId;
    private Integer quantity;
    private Instant acquiredAt;

    public static InventoryItem none(Long accountId, Long itemDefId, Instant now) {
        InventoryItem result = new InventoryItem();
        result.accountId = accountId;
        result.itemDefId = itemDefId;
        result.quantity = 0;
        result.acquiredAt = now;
        return result;
    }

    public void add(int count) {
        quantity = Math.addExact(quantity, count);
    }

    public void take(int count) {
        if (count > quantity) {
            throw new IllegalStateException("Account " + accountId + " has only " + quantity + " of item " + itemDefId);
        }
        quantity -= count;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private Long accountId;
        private Long itemDefId;
    }
}
