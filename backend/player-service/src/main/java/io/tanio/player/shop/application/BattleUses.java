package io.tanio.player.shop.application;

import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.shop.domain.Catalog;
import io.tanio.player.shop.domain.InventoryItem;
import io.tanio.player.shop.domain.InventoryReason;
import io.tanio.player.shop.domain.InventoryRepository;
import io.tanio.player.shop.domain.InventoryTx;
import io.tanio.player.shop.domain.InventoryTxRepository;
import io.tanio.player.shop.domain.Item;
import io.tanio.player.shop.domain.ItemCategory;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Equipment used in battle leaves the inventory afterwards (economy-and-shop.md §4.1, D143): the game-server counts the uses of a
 * life, ranking passes them on in ResultRecorded, and this takes them out, once per life and item, never below 0. What wasn't
 * owned any more is noted as missing; the nightly check "battle-uses" names players with many.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BattleUses {

    private final InventoryRepository inventory;
    private final InventoryTxRepository history;
    private final CatalogCache catalog;
    private final ProfileService profiles;
    private final Clock clock;

    /**
     * Locks the player and takes the uses of one life. Also for a banned account and an old life: the items were used. Codes that
     * aren't equipment are a bug of a game-server and only logged.
     *
     * @param used item code → uses; null or empty = nothing
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void take(Long accountId, String lifeId, Map<String, Integer> used) {
        if (used == null || used.isEmpty()) {
            return;
        }
        Player player = profiles.lock(accountId);
        Catalog items = catalog.get();
        for (Map.Entry<String, Integer> entry : used.entrySet()) {
            Optional<Item> item = items.find(entry.getKey()).filter(i -> i.getCategory() == ItemCategory.EQUIPMENT);
            int count = entry.getValue() == null ? 0 : entry.getValue();
            if (!item.isPresent() || count <= 0) {
                log.error("Life {} of account {}: {} uses of {}, which isn't equipment", lifeId, accountId, count, entry.getKey());
                continue;
            }
            take(player, item.get().getId(), count, lifeId);
        }
    }

    private void take(Player player, Long itemId, int count, String lifeId) {
        Long accountId = player.getAccountId();
        if (history.existsByAccountIdAndReasonAndRefIdAndItemDefId(accountId, InventoryReason.BATTLE_USE, lifeId, itemId)) {
            log.warn("Life {} of account {}: item {} was taken already", lifeId, accountId, itemId);
            return;
        }
        InventoryItem row = inventory.findById(new InventoryItem.Key(accountId, itemId))
                .orElseGet(() -> InventoryItem.none(accountId, itemId, clock.instant()));
        int taken = Math.min(count, row.getQuantity());
        if (taken > 0) {
            row.take(taken);
            inventory.save(row);
        }
        history.save(InventoryTx.of(row, taken, count - taken, InventoryReason.BATTLE_USE, lifeId, clock.instant()));
        if (taken < count) {
            log.info("Life {} of account {}: {} uses of item {}, but only {} owned", lifeId, accountId, count, itemId, taken);
        }
    }

    /** Newest first, for the admin pages. */
    public PageResponse<BattleUseInfo> history(Long accountId, PageQuery page) {
        profiles.get(accountId); // an unknown player is a 404, not an empty list
        Catalog all = catalog.get();
        return page.answer(history.history(accountId, InventoryReason.BATTLE_USE, page.beforeId(), page.rows()),
                t -> BattleUseInfo.of(t, all.item(t.getItemDefId()).map(Item::getCode).orElse(null)), InventoryTx::getId);
    }
}
