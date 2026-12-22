package io.tanio.player.shop.application;

import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.shop.domain.Catalog;
import io.tanio.player.shop.domain.Item;
import io.tanio.player.shop.domain.ItemCategory;
import io.tanio.player.shop.domain.Loadout;
import io.tanio.player.shop.domain.LoadoutRepository;
import java.time.Clock;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** What a player wears and takes into battle. */
@Service
@RequiredArgsConstructor
public class LoadoutService {

    private final LoadoutRepository loadouts;
    private final InventoryService inventory;
    private final CatalogCache catalog;
    private final ProfileService profiles;
    private final Transactions transactions;
    private final Clock clock;

    /** The standard look and 4 empty slots. Part of the transaction that creates a player. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void createStandard(Long accountId) {
        loadouts.save(Loadout.standard(accountId));
    }

    public LoadoutInfo info(Player player) {
        Loadout loadout = get(player);
        return new LoadoutInfo(loadout.getAvatarItemId(), loadout.getCannonShapeItemId(), loadout.getSkinItemId(), loadout.slots());
    }

    /** The look for the battle as item codes (lobby.md §4.2); empty = the standard look. */
    public LookCodes lookCodes(Player player) {
        Loadout loadout = get(player);
        Catalog items = catalog.get();
        return new LookCodes(code(items, loadout.getAvatarItemId()), code(items, loadout.getCannonShapeItemId()),
                code(items, loadout.getSkinItemId()));
    }

    /**
     * The equipment for the battle (lobby.md §4.2): item code → owned, in slot order; empty and used-up slots are left out. The lobby
     * cuts each count at the per-match limit of the game data.
     */
    public Map<String, Integer> battleEquipment(Player player) {
        Catalog items = catalog.get();
        Map<String, Integer> equipment = new LinkedHashMap<>();
        for (Long itemId : get(player).slots()) {
            if (itemId != null) {
                int owned = inventory.owned(player, itemId);
                Optional<Item> item = items.item(itemId);
                if (owned > 0 && item.isPresent()) {
                    equipment.put(item.get().getCode(), owned);
                }
            }
        }
        return equipment;
    }

    private static String code(Catalog items, Long itemId) {
        return itemId == null ? "" : items.item(itemId).map(Item::getCode).orElse("");
    }

    /** The player changes everything at once: what is empty becomes the standard look or an empty slot. */
    public LoadoutInfo change(Long accountId, LoadoutInfo wanted) {
        return transactions.run(() -> {
            Player player = profiles.lockActive(accountId);
            checkLook(player, wanted.getAvatarId(), ItemCategory.AVATAR);
            checkLook(player, wanted.getCannonShapeId(), ItemCategory.CANNON_SHAPE);
            checkLook(player, wanted.getSkinId(), ItemCategory.SKIN);
            checkSlots(wanted.getSlots());
            Loadout loadout = get(player);
            if (loadout.changeLook(wanted.getAvatarId(), wanted.getCannonShapeId(), wanted.getSkinId())) {
                player.changeLook(clock.instant());
            }
            loadout.changeSlots(wanted.getSlots());
            return info(player);
        });
    }

    /** An admin took this item. If the player was wearing it, they get the standard look. Slots stay: they may be empty of items. */
    @Transactional(propagation = Propagation.MANDATORY)
    void takeOff(Player player, Long itemId) {
        profiles.checkLocked(player);
        if (get(player).takeOff(itemId)) {
            player.changeLook(clock.instant());
        }
    }

    private void checkLook(Player player, Long itemId, ItemCategory category) {
        if (itemId == null) {
            return;
        }
        checkCategory(itemId, category);
        if (inventory.owned(player, itemId) == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "ITEM_NOT_OWNED", "Item " + itemId + " doesn't belong to the player");
        }
    }

    /** An item in a slot may be used up. In battle counts what the player really has. */
    private void checkSlots(List<Long> itemIds) {
        Set<Long> seen = new HashSet<>();
        for (Long itemId : itemIds) {
            if (itemId != null) {
                checkCategory(itemId, ItemCategory.EQUIPMENT);
                if (!seen.add(itemId)) {
                    throw wrongItem("Item " + itemId + " is in two slots");
                }
            }
        }
    }

    private void checkCategory(Long itemId, ItemCategory category) {
        if (!catalog.get().item(itemId).filter(item -> item.getCategory() == category).isPresent()) {
            throw wrongItem("Item " + itemId + " isn't " + category);
        }
    }

    private Loadout get(Player player) {
        return loadouts.findById(player.getAccountId())
                .orElseThrow(() -> new IllegalStateException("Player " + player.getAccountId() + " has no loadout"));
    }

    private static ApiException wrongItem(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "LOADOUT_WRONG_ITEM", message);
    }
}
