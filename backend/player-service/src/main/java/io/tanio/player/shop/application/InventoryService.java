package io.tanio.player.shop.application;

import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.DailyExpBoxes;
import io.tanio.player.shop.domain.InventoryItem;
import io.tanio.player.shop.domain.InventoryRepository;
import io.tanio.player.shop.domain.PurchaseRepository;
import io.tanio.player.shop.domain.ShopOffer;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The items of a player: the table "inventory". Players get items through {@link RewardService}. */
@Service
@RequiredArgsConstructor
public class InventoryService {

    private final InventoryRepository inventory;
    private final PurchaseRepository purchases;
    private final CatalogCache catalog;
    private final DailyExpBoxes expBoxes;
    private final ProfileService profiles;
    private final Clock clock;

    public InventoryInfo info(Long accountId) {
        Player player = profiles.get(accountId);
        return new InventoryInfo(items(player), limitedOffersBought(player), expBoxes.leftToday(player));
    }

    public List<OwnedItem> items(Player player) {
        return inventory.findByAccountIdAndQuantityGreaterThanOrderByItemDefId(player.getAccountId(), 0).stream()
                .map(OwnedItem::of)
                .collect(Collectors.toList());
    }

    /** How many of this item the player has, 0 if none. */
    public int owned(Player player, Long itemId) {
        return inventory.findById(new InventoryItem.Key(player.getAccountId(), itemId)).map(InventoryItem::getQuantity).orElse(0);
    }

    /** @return how many the player has now */
    @Transactional(propagation = Propagation.MANDATORY)
    int add(Player player, Long itemId, int count) {
        profiles.checkLocked(player);
        InventoryItem row = inventory.findById(new InventoryItem.Key(player.getAccountId(), itemId))
                .orElseGet(() -> InventoryItem.none(player.getAccountId(), itemId, clock.instant()));
        row.add(count);
        inventory.save(row);
        return row.getQuantity();
    }

    /** @param count at most as many as the player has */
    @Transactional(propagation = Propagation.MANDATORY)
    void take(Player player, Long itemId, int count) {
        profiles.checkLocked(player);
        inventory.findById(new InventoryItem.Key(player.getAccountId(), itemId)).orElseThrow(IllegalStateException::new).take(count);
    }

    private Map<Long, Integer> limitedOffersBought(Player player) {
        Set<Long> limited = catalog.get().offersOnSale(clock.instant()).stream()
                .filter(offer -> offer.getLimitPerAccount() != null)
                .map(ShopOffer::getId)
                .collect(Collectors.toSet());
        Map<Long, Integer> bought = new TreeMap<>();
        if (!limited.isEmpty()) {
            purchases.offerIds(player.getAccountId(), limited).forEach(id -> bought.merge(id, 1, Integer::sum));
        }
        return bought;
    }
}
