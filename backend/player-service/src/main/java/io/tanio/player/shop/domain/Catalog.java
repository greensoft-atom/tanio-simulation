package io.tanio.player.shop.domain;

import io.tanio.common.data.Json;
import io.tanio.common.gamedata.Reward;
import io.tanio.game.data.TankClass;
import io.tanio.game.data.TankClasses;
import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * All items and offers together. Everything is checked when it's built, so a mistake in the tables is found before a
 * player pays for it. It never changes after it was built.
 */
public class Catalog {

    private final Map<Long, Item> items = new LinkedHashMap<>();
    private final Map<String, Item> itemsByCode = new LinkedHashMap<>();
    private final List<ShopOffer> offers;

    public Catalog(List<ItemDef> itemRows, List<ShopOffer> offerRows, TankClasses tankClasses, Json json) {
        itemRows.stream().sorted(Comparator.comparing(ItemDef::getId)).map(row -> Item.of(row, json)).forEach(item -> {
            items.put(item.getId(), item);
            itemsByCode.put(item.getCode(), item);
        });
        items.values().forEach(item -> check(item, tankClasses));
        offerRows.forEach(this::check);
        offers = offerRows.stream()
                .sorted(Comparator.comparing(ShopOffer::getSort).thenComparing(ShopOffer::getId))
                .collect(Collectors.toList());
    }

    // ---------------------------------------------------------------- read

    /** All, also the disabled ones: somebody may still own them. */
    public Collection<Item> items() {
        return Collections.unmodifiableCollection(items.values());
    }

    public Optional<Item> item(Long id) {
        return Optional.ofNullable(items.get(id));
    }

    /** An item by its code, for codes from outside: the game-server's item uses. */
    public Optional<Item> find(String code) {
        return Optional.ofNullable(itemsByCode.get(code));
    }

    /** For the items of a reward. They were checked, so the item exists. */
    public Item item(String code) {
        Item item = itemsByCode.get(code);
        if (item == null) {
            throw new IllegalStateException("item_def: there's no item " + code);
        }
        return item;
    }

    /** All, in the order of the shop page. */
    public List<ShopOffer> offers() {
        return Collections.unmodifiableList(offers);
    }

    public List<ShopOffer> offersOnSale(Instant now) {
        return offers.stream().filter(offer -> isOnSale(offer, now)).collect(Collectors.toList());
    }

    public Optional<ShopOffer> offerOnSale(Long id, Instant now) {
        return offers.stream().filter(offer -> offer.getId().equals(id) && isOnSale(offer, now)).findFirst();
    }

    private boolean isOnSale(ShopOffer offer, Instant now) {
        return offer.isOnSale(now) && items.get(offer.getItemDefId()).isEnabled();
    }

    // ---------------------------------------------------------------- check

    private void check(Item item, TankClasses tankClasses) {
        if (item.getCategory() == ItemCategory.TANK_CLASS) {
            require(tankClasses.find(item.getTankClass()).map(TankClass::getTier).orElse(0) > 1, item, "needs a tank class of tier 2 or 3");
        }
        if (item.getCategory() == ItemCategory.PACKAGE) {
            checkContents(item);
        }
    }

    private void checkContents(Item box) {
        long different = box.getContents().getItems().stream().map(Reward.Item::getCode).distinct().count();
        require(different == box.getContents().getItems().size(), box, "has the same item twice");
        for (Reward.Item part : box.getContents().getItems()) {
            Item item = itemsByCode.get(part.getCode());
            require(item != null, box, "contains " + part.getCode() + ", which doesn't exist");
            require(item.getCategory() != ItemCategory.PACKAGE, box, "contains another package");
            require(part.getQty() == 1 || item.getCategory().isCountable(), box, "can contain " + part.getCode() + " only once");
            require(item.getRequiredLevel() <= box.getRequiredLevel(), box,
                    "contains " + part.getCode() + ", so it needs a required_level of at least " + item.getRequiredLevel());
        }
    }

    /**
     * Checks one offer, a row of the table or a wish of an admin.
     *
     * @throws IllegalStateException the message says what is wrong
     */
    public void check(ShopOffer offer) {
        Item item = items.get(offer.getItemDefId());
        require(item != null, offer, "there's no item " + offer.getItemDefId());
        Long blue = offer.getPriceBlue();
        Long red = offer.getPriceRed();
        require(blue != null || red != null, offer, "it needs a price in blue, in red or in both");
        require((blue == null || blue > 0) && (red == null || red > 0), offer, "a price must be above 0");
        if (item.getCategory() == ItemCategory.CANNON_SHAPE || item.getCategory() == ItemCategory.AVATAR) {
            require(blue == null || red == null, offer, "a cannon shape or avatar is sold for blue only or red only");
        }
        if (item.getCategory() == ItemCategory.PACKAGE) {
            require((blue == null || item.getContents().getBlue() == 0) && (red == null || item.getContents().getRed() == 0), offer,
                    "a package can't be sold for the same gems that are in it");
        }
        require(offer.getQuantity() >= 1, offer, "the quantity must be 1 or more");
        require(offer.getQuantity() == 1 || item.getCategory().isCountable(), offer, "a player can have this item only once, so the quantity is 1");
        require(offer.getDiscountPct() >= 0 && offer.getDiscountPct() < 100, offer, "the discount is 0-99 %");
        require(offer.getLimitPerAccount() == null || offer.getLimitPerAccount() >= 1, offer, "the limit per account must be 1 or more, or empty");
        require(offer.getStartsAt() == null || offer.getEndsAt() == null || offer.getStartsAt().isBefore(offer.getEndsAt()), offer,
                "the end must be after the start");
    }

    private static void require(boolean ok, Item item, String problem) {
        if (!ok) {
            throw new IllegalStateException("item_def: " + item.getCode() + " " + problem);
        }
    }

    private static void require(boolean ok, ShopOffer offer, String problem) {
        if (!ok) {
            throw new IllegalStateException((offer.getId() == null ? "New offer" : "Offer " + offer.getId()) + ": " + problem);
        }
    }
}
