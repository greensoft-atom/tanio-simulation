package io.tanio.player.shop.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.data.Json;
import io.tanio.common.gamedata.Reward;
import io.tanio.common.gamedata.TankClasses;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Mistakes in the tables item_def and shop_offer that must be found when they're read. */
class CatalogTest {

    private static final Instant NOON = Instant.parse("2026-12-21T12:00:00Z");
    private static final long MINE = 1;
    private static final long SHAPE = 2;
    private static final long BOX = 3;
    private static final long CLASS = 4;

    private final List<ItemDef> items = new ArrayList<>();

    CatalogTest() {
        add(ItemCategory.EQUIPMENT, "MINE", null, 1);
        add(ItemCategory.CANNON_SHAPE, "SHAPE", "{'style': 'blue'}", 5);
        add(ItemCategory.EXP_BOX, "BOX", "{'exp': 500}", 1);
        add(ItemCategory.TANK_CLASS, "CLASS", "{'class': 'TripleCanon'}", 10);
    }

    @Test
    void whatIsInAnItem() {
        add(ItemCategory.PACKAGE, "PACK", "{'blue': 100, 'items': [{'code': 'MINE', 'qty': 5}, {'code': 'BOX', 'qty': 2}]}", 1);
        Catalog catalog = catalog();
        assertThat(catalog.item("MINE").asReward(3)).isEqualTo(Reward.item("MINE", 3));
        assertThat(catalog.item("BOX").getExp()).isEqualTo(500);
        assertThat(catalog.item("CLASS").getTankClass()).isEqualTo("TripleCanon");
        assertThat(catalog.item("PACK").asReward(1).getItems()).hasSize(2);
        assertThat(catalog.item(99L)).isEmpty();
    }

    @Test
    void wrongItemsAreRefused() {
        refused(ItemCategory.EXP_BOX, "{'exp': 0}", 1, "needs attributes like");
        refused(ItemCategory.EXP_BOX, null, 1, "needs attributes like");
        refused(ItemCategory.TANK_CLASS, "{'klass': 'TripleCanon'}", 1, "needs attributes like");
        refused(ItemCategory.TANK_CLASS, "{'class': 'NoSuchClass'}", 1, "tier 2 or 3");
        refused(ItemCategory.TANK_CLASS, "{'class': 'Sniper'}", 1, "tier 2 or 3");
        refused(ItemCategory.AVATAR, null, 0, "required_level");
        refused(ItemCategory.PACKAGE, "{}", 1, "needs attributes like");
        refused(ItemCategory.PACKAGE, "{'items': [{'code': 'NOTHING', 'qty': 1}]}", 1, "doesn't exist");
        refused(ItemCategory.PACKAGE, "{'items': [{'code': 'X', 'qty': 1}]}", 1, "another package");
        refused(ItemCategory.PACKAGE, "{'items': [{'code': 'MINE', 'qty': 1}, {'code': 'MINE', 'qty': 2}]}", 1, "twice");
        refused(ItemCategory.PACKAGE, "{'items': [{'code': 'SHAPE', 'qty': 2}]}", 5, "only once");
        refused(ItemCategory.PACKAGE, "{'items': [{'code': 'SHAPE', 'qty': 1}]}", 4, "at least 5");

        items.add(new ItemDef(5L, ItemCategory.AVATAR, "X", "{\"ko\": \"x\"}", null, false, 1, true));
        assertThatThrownBy(this::catalog).hasMessageContaining("name in English");
        items.set(4, new ItemDef(5L, ItemCategory.AVATAR, "X", "{\"en\": \"x\"}", null, true, 1, true));
        assertThatThrownBy(this::catalog).hasMessageContaining("stackable");
    }

    @Test
    void wrongOffersAreRefused() {
        Catalog catalog = catalog();
        catalog.check(offer(MINE, 10, 20L, 2L));
        catalog.check(offer(BOX, 3, 20L, null));
        catalog.check(offer(CLASS, 1, 1500L, 150L));
        wrong(catalog, offer(99, 1, 20L, null), "no item 99");
        wrong(catalog, offer(MINE, 1, null, null), "needs a price");
        wrong(catalog, offer(MINE, 1, 0L, null), "above 0");
        wrong(catalog, offer(MINE, 1, 20L, -2L), "above 0");
        wrong(catalog, offer(MINE, 0, 20L, null), "quantity");
        wrong(catalog, offer(SHAPE, 2, 20L, null), "only once");
        wrong(catalog, offer(CLASS, 2, 20L, null), "only once");
        wrong(catalog, offer(SHAPE, 1, 20L, 2L), "blue only or red only");

        ShopOffer offer = offer(MINE, 1, 20L, null);
        offer.price(20L, null, 100);
        wrong(catalog, offer, "discount");
        offer.price(20L, null, 0);
        offer.sell(1, 0);
        wrong(catalog, offer, "limit");
        offer.sell(1, null);
        offer.show(true, NOON, NOON, 0);
        wrong(catalog, offer, "after the start");
    }

    @Test
    void aPackageIsNotSoldForTheGemsThatAreInIt() {
        add(ItemCategory.PACKAGE, "PACK", "{'blue': 100}", 1);
        Catalog catalog = catalog();
        catalog.check(offer(5, 1, null, 9L));
        wrong(catalog, offer(5, 1, 90L, null), "same gems");
        wrong(catalog, offer(5, 1, 90L, 9L), "same gems");
        wrong(catalog, offer(5, 2, null, 9L), "only once");
    }

    @Test
    void theTimeOfAnOffer() {
        ShopOffer offer = offer(MINE, 1, 20L, null);
        assertThat(offer.isOnSale(NOON)).isTrue();
        offer.show(true, NOON, NOON.plusSeconds(60), 0);
        assertThat(offer.isOnSale(NOON.minusMillis(1))).isFalse();
        assertThat(offer.isOnSale(NOON)).isTrue();
        assertThat(offer.isOnSale(NOON.plusSeconds(60))).as("the end isn't part of it").isFalse();
        offer.show(false, null, null, 0);
        assertThat(offer.isOnSale(NOON)).isFalse();
    }

    private void add(ItemCategory category, String code, String attributes, int requiredLevel) {
        items.add(new ItemDef(items.size() + 1L, category, code, "{\"en\": \"x\"}", attributes == null ? null : attributes.replace('\'', '"'),
                category == ItemCategory.EQUIPMENT, requiredLevel, true));
    }

    private void refused(ItemCategory category, String attributes, int requiredLevel, String message) {
        add(category, "X", attributes, requiredLevel);
        assertThatThrownBy(this::catalog).as(attributes).isInstanceOf(IllegalStateException.class).hasMessageContaining(message);
        items.remove(items.size() - 1);
    }

    private static void wrong(Catalog catalog, ShopOffer offer, String message) {
        assertThatThrownBy(() -> catalog.check(offer)).isInstanceOf(IllegalStateException.class).hasMessageContaining(message);
    }

    private static ShopOffer offer(long item, int quantity, Long blue, Long red) {
        ShopOffer offer = ShopOffer.of(item);
        offer.sell(quantity, null);
        offer.price(blue, red, 0);
        offer.show(true, null, null, 0);
        return offer;
    }

    private Catalog catalog() {
        return new Catalog(items, Collections.emptyList(), TankClasses.load(), new Json(new ObjectMapper()));
    }
}
