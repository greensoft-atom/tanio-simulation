package io.tanio.player.shop.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryRepository extends JpaRepository<InventoryItem, InventoryItem.Key> {

    /** Without the rows that are used up. */
    List<InventoryItem> findByAccountIdAndQuantityGreaterThanOrderByItemDefId(Long accountId, int quantity);
}
