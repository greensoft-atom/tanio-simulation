package io.tanio.player.shop.application;

import io.tanio.common.error.ApiException;
import io.tanio.common.gamedata.Reward;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.LevelService;
import io.tanio.player.progression.application.TankClassService;
import io.tanio.player.progression.domain.UnlockSource;
import io.tanio.player.shop.domain.Catalog;
import io.tanio.player.shop.domain.Item;
import io.tanio.player.shop.domain.ItemCategory;
import io.tanio.player.wallet.application.WalletService;
import io.tanio.player.wallet.domain.Currency;
import io.tanio.player.wallet.domain.WalletReason;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gives things to a player, whatever they are: gems, exp, items, tank classes. The shop and the admin use it, later also
 * quests and reward boxes. So there is one place that knows what happens with an exp box or a tank class.
 */
@Service
@RequiredArgsConstructor
public class RewardService {

    /** The limits of the admin's gems and items endpoints, against typing mistakes in a gift for many players. */
    public static final long GIFT_MAX = 1_000_000;
    public static final int GIFT_MAX_ITEMS = 1_000;

    private final CatalogCache catalog;
    private final ProfileService profiles;
    private final InventoryService inventory;
    private final LoadoutService loadouts;
    private final LevelService levels;
    private final TankClassService tankClasses;
    private final WalletService wallets;

    /** Refuses if something in it is useless for this player: a look that they own already, a tank class without its parent. */
    public void check(Player player, Reward reward) {
        List<String> classes = new ArrayList<>();
        for (Reward.Item part : reward.getItems()) {
            Item item = catalog.get().item(part.getCode());
            if (item.getCategory() == ItemCategory.TANK_CLASS) {
                classes.add(item.getTankClass());
            } else if (item.getCategory().isLook() && inventory.owned(player, item.getId()) > 0) {
                throw refused("SHOP_ALREADY_OWNED", item.getCode() + " belongs to the player already");
            }
        }
        tankClasses.check(player, classes);
    }

    /**
     * The rule for boxes, quests and campaigns (D159): gems, exp and countable items (equipment, exp boxes), and something in it.
     * Looks and tank classes are given with the admin's items endpoint, so a claim can never fail because the player owns one.
     *
     * @throws IllegalArgumentException with the reason for the admin
     */
    public void checkGift(Reward reward) {
        if (reward.containsNothing()) {
            throw new IllegalArgumentException("reward: it gives nothing. Write for example {\"blue\": 30, \"exp\": 100}");
        }
        if (reward.getBlue() > GIFT_MAX || reward.getRed() > GIFT_MAX || reward.getExp() > GIFT_MAX) {
            throw new IllegalArgumentException("reward: at most " + GIFT_MAX + " gems of each colour and exp, the limits of the admin's"
                    + " gems endpoint");
        }
        Catalog all = catalog.get();
        for (Reward.Item part : reward.getItems()) {
            Item item;
            try {
                item = all.item(part.getCode());
            } catch (IllegalStateException e) {
                throw new IllegalArgumentException("reward: there's no item " + part.getCode());
            }
            if (part.getQty() > GIFT_MAX_ITEMS) {
                throw new IllegalArgumentException("reward: at most " + GIFT_MAX_ITEMS + " of " + part.getCode());
            }
            if (!item.getCategory().isCountable()) {
                throw new IllegalArgumentException("reward: " + part.getCode() + " is " + item.getCategory()
                        + ". A gift can hold only equipment and exp boxes; give looks and tank classes with the items endpoint");
            }
        }
    }

    /**
     * @param player locked by the caller
     * @param reason for the gem history, with refId, see {@link WalletReason}
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Received give(Player player, Reward reward, WalletReason reason, String refId) {
        profiles.checkLocked(player);
        check(player, reward);
        giveGems(player, Currency.BLUE, reward.getBlue(), reason, refId);
        giveGems(player, Currency.RED, reward.getRed(), reason, refId);

        List<Received.ReceivedItem> items = new ArrayList<>();
        List<String> classes = new ArrayList<>();
        long exp = reward.getExp();
        Catalog all = catalog.get();
        for (Reward.Item part : reward.getItems()) {
            Item item = all.item(part.getCode());
            switch (item.getCategory()) {
                case EXP_BOX:
                    exp += item.getExp() * part.getQty();
                    break;
                case TANK_CLASS:
                    tankClasses.unlock(player, item.getTankClass(), reason == WalletReason.ADMIN ? UnlockSource.ADMIN : UnlockSource.PURCHASE);
                    classes.add(item.getTankClass());
                    break;
                case PACKAGE:
                    throw new IllegalStateException("A reward can't contain the package " + item.getCode());
                default:
                    int owned = inventory.add(player, item.getId(), part.getQty());
                    items.add(new Received.ReceivedItem(item.getId(), part.getQty(), owned));
            }
        }
        Reward gifts = exp == 0 ? Reward.NOTHING : levels.addExp(player, exp);
        return new Received(items, classes, exp, reward.getBlue() + gifts.getBlue(), reward.getRed() + gifts.getRed());
    }

    /** For the admin: also items that aren't sold, and without the required level. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void giveItem(Player player, Long itemId, int quantity, String refId) {
        Item item = item(itemId, quantity);
        give(player, item.asReward(quantity), WalletReason.ADMIN, refId);
    }

    /** For the admin. A look that the player is wearing is taken off. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void takeItem(Player player, Long itemId, int quantity) {
        Item item = item(itemId, quantity);
        switch (item.getCategory()) {
            case EXP_BOX:
            case PACKAGE:
                throw refused("ITEM_CANT_BE_TAKEN", item.getCode() + " was opened when the player got it. Levels are never taken back,"
                        + " and the contents can be taken one by one");
            case TANK_CLASS:
                tankClasses.takeBack(player, item.getTankClass());
                break;
            default:
                int owned = inventory.owned(player, itemId);
                if (owned < quantity) {
                    throw refused("ITEM_NOT_OWNED", "The player has " + owned + " of " + item.getCode());
                }
                inventory.take(player, itemId, quantity);
                loadouts.takeOff(player, itemId);
        }
    }

    private Item item(Long itemId, int quantity) {
        Item item = catalog.get().item(itemId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "ITEM_NOT_FOUND", "There's no item with this id"));
        if (quantity > 1 && !item.getCategory().isCountable()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "quantity: a player can have " + item.getCode() + " only once");
        }
        return item;
    }

    private void giveGems(Player player, Currency currency, long gems, WalletReason reason, String refId) {
        if (gems > 0) {
            wallets.change(player, currency, gems, reason, refId);
        }
    }

    private static ApiException refused(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
