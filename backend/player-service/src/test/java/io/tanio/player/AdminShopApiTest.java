package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.player.shop.application.OfferService;
import io.tanio.test.Answer;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** What an admin can do with the shop and with the items of a player. */
class AdminShopApiTest extends ApiTest {

    @Autowired
    private OfferService offers;

    @Test
    void offersAreCreatedChangedAndSwitchedOff() throws Exception {
        long account = newPlayer(1, 100, 0);
        long id = newOffer("MINE", "'priceBlue': 50, 'quantity': 3, 'discountPct': 17, 'limitPerAccount': 9");
        assertThat(post(account, "/shop/purchase", body(id, "BLUE", 50)).getStatus()).as("works at once").isEqualTo(200);

        Answer changed = put(ADMIN, "/admin/player/offers/" + id, "{'itemId': 141, 'priceBlue': 40, 'quantity': 3, 'reason': 'cheaper'}");
        assertThat(changed.text("priceBlue")).isEqualTo("40");
        assertThat(changed.getBody().get("limitPerAccount").isNull()).as("always the complete offer").isTrue();
        assertThat(post(account, "/shop/purchase", body(id, "BLUE", 50)).errorCode()).isEqualTo("SHOP_PRICE_CHANGED");

        switchOff(id, "MINE");
        assertThat(post(account, "/shop/purchase", body(id, "BLUE", 40)).errorCode()).isEqualTo("SHOP_OFFER_NOT_FOUND");
        JsonNode all = get(ADMIN, "/admin/player/offers").getBody();
        assertThat(all.get("offers").findValuesAsText("id")).as("an admin sees it").contains(String.valueOf(id));
        assertThat(all.get("items").size()).isGreaterThanOrEqualTo(143);

        JsonNode audit = get(ADMIN, "/admin/player/audit?targetType=OFFER&targetId=" + id).getBody().get("items");
        assertThat(audit.findValuesAsText("action")).containsExactly("OFFER_CHANGE", "OFFER_CHANGE", "OFFER_CREATE");
        assertThat(audit.at("/1/details/old/priceBlue").asInt()).isEqualTo(50);
        assertThat(audit.at("/1/details/new/priceBlue").asInt()).isEqualTo(40);
    }

    @Test
    void aWrongOfferIsRefused() throws Exception {
        int before = count("shop_offer");
        assertThat(create("'itemId': 141")).isEqualTo("SHOP_OFFER_INVALID");
        assertThat(create("'itemId': 141, 'priceBlue': 0")).isEqualTo("SHOP_OFFER_INVALID");
        assertThat(create("'itemId': 99999, 'priceBlue': 5")).isEqualTo("SHOP_OFFER_INVALID");
        assertThat(create("'itemId': 2, 'priceBlue': 5, 'priceRed': 5")).isEqualTo("SHOP_OFFER_INVALID");
        assertThat(create("'priceBlue': 5")).isEqualTo("VALIDATION_FAILED");
        assertThat(post(ADMIN, "/admin/player/offers", "{'itemId': 141, 'priceBlue': 5}").errorCode()).as("no reason").isEqualTo("VALIDATION_FAILED");
        assertThat(post(1, "/admin/player/offers", "{'itemId': 141, 'priceBlue': 5, 'reason': 'for me'}").errorCode()).isEqualTo("FORBIDDEN");
        assertThat(count("shop_offer")).isEqualTo(before);

        long mine = offer("MINE");
        assertThat(put(ADMIN, "/admin/player/offers/" + mine, "{'itemId': 142, 'priceBlue': 5, 'reason': 'another item'}").errorCode()).isEqualTo("SHOP_OFFER_INVALID");
        assertThat(put(ADMIN, "/admin/player/offers/" + mine, "{'itemId': 141, 'priceBlue': -5, 'reason': 'wrong price'}").errorCode()).isEqualTo("SHOP_OFFER_INVALID");
        assertThat(put(ADMIN, "/admin/player/offers/99999", "{'itemId': 141, 'priceBlue': 5, 'reason': 'no such offer'}").errorCode()).isEqualTo("SHOP_OFFER_NOT_FOUND");
        assertThat(db.queryForObject("SELECT price_blue FROM shop_offer WHERE id = ?", Long.class, mine)).isEqualTo(20);
    }

    @Test
    void purchasesOfAPlayer() throws Exception {
        long account = newPlayer(1, 100, 10);
        buy(account, "MINE", "BLUE", 20);
        buy(account, "SCOPE", "RED", 3);
        JsonNode page = get(ADMIN, "/admin/player/players/" + account + "/purchases").getBody().get("items");
        assertThat(page).hasSize(2);
        assertThat(page.at("/0/itemCode").asText() + " " + page.at("/0/price") + " " + page.at("/0/currency").asText()).isEqualTo("SCOPE 3 RED");
        assertThat(get(ADMIN, "/admin/player/players/888/purchases").errorCode()).isEqualTo("PLAYER_NOT_FOUND");
        assertThat(get(account, "/admin/player/players/" + account + "/purchases").errorCode()).isEqualTo("FORBIDDEN");
    }

    @Test
    void giveAndTakeItems() throws Exception {
        long account = newPlayer(1, 0, 0);
        Answer given = items(account, "MINE", 5);
        assertThat(given.getBody().get("items").toString()).isEqualTo("[{\"itemId\":141,\"quantity\":5}]");
        assertThat(given.getBody()).as("the same object as the page of the player").isEqualTo(get(ADMIN, "/admin/player/players/" + account).getBody());
        assertThat(items(account, "MINE", -6).errorCode()).isEqualTo("ITEM_NOT_OWNED");
        assertThat(items(account, "MINE", -5).getBody().get("items")).isEmpty();
        assertThat(items(account, "MINE", 1).text("items.0.quantity")).as("again after 0").isEqualTo("1");
        assertThat(items(account, "MINE", 0).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(items(account, "MINE", 1001).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(items(888, "MINE", 1).errorCode()).isEqualTo("PLAYER_NOT_FOUND");
        assertThat(post(ADMIN, "/admin/player/players/" + account + "/items", "{'itemId': 99999, 'quantity': 1, 'reason': 'ticket 1234'}").errorCode())
                .isEqualTo("ITEM_NOT_FOUND");
        JsonNode audit = get(ADMIN, "/admin/player/audit?targetType=ACCOUNT&targetId=" + account).getBody().get("items");
        assertThat(audit).as("a refused change isn't in the history").hasSize(3);
        assertThat(audit.at("/1/details").toString()).isEqualTo("{\"before\":5,\"itemId\":141,\"quantity\":-5}");
    }

    @Test
    void aLookIsTakenOff() throws Exception {
        long account = newPlayer(1, 0, 0);
        assertThat(items(account, "SHAPE_LAVA", 2).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(items(account, "SHAPE_LAVA", 1).getStatus()).as("without the level 45").isEqualTo(200);
        assertThat(items(account, "SHAPE_LAVA", 1).errorCode()).isEqualTo("SHOP_ALREADY_OWNED");
        put(account, "/me/loadout", "{'cannonShapeId': 10, 'slots': [141, null, null, null]}");
        Answer taken = items(account, "SHAPE_LAVA", -1);
        assertThat(taken.getBody().get("loadout").toString()).isEqualTo("{\"avatarId\":null,\"cannonShapeId\":null,\"skinId\":null,\"slots\":[141,null,null,null]}");
        assertThat(player("profile_version", account)).isEqualTo(3);
    }

    @Test
    void boxesAndClasses() throws Exception {
        long account = newPlayer(1, 0, 0);
        Answer box = items(account, "EXP_BOX_S", 2);
        assertThat(box.text("player.totalExp")).isEqualTo("1000");
        assertThat(box.text("wallet.blue")).as("level 5, no new grade").isEqualTo("0");
        assertThat(items(account, "EXP_BOX_S", -1).errorCode()).isEqualTo("ITEM_CANT_BE_TAKEN");

        assertThat(items(account, "CLASS_Septa", 1).errorCode()).isEqualTo("CLASS_PARENT_MISSING");
        items(account, "CLASS_TripleCanon", 1);
        assertThat(items(account, "CLASS_Septa", 1).text("tankClasses.freeChoices")).isEqualTo("1");
        assertThat(items(account, "CLASS_TripleCanon", -1).errorCode()).isEqualTo("CLASS_HAS_CHILDREN");
        assertThat(items(account, "CLASS_Septa", -2).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(items(account, "CLASS_Septa", -1).getStatus()).isEqualTo(200);
        assertThat(items(account, "CLASS_TripleCanon", -1).getBody().at("/tankClasses/unlocked")).hasSize(5);
        assertThat(items(account, "CLASS_TripleCanon", -1).errorCode()).isEqualTo("ITEM_NOT_OWNED");
    }

    @Test
    void aBannedPlayerCanBeCorrected() throws Exception {
        long account = newPlayer(1, 0, 0);
        db.update("UPDATE player SET status = 'BANNED' WHERE account_id = ?", account);
        assertThat(items(account, "MINE", 1).getStatus()).isEqualTo(200);
    }

    @Test
    void aDoubleClickGivesTheItemsOnce() throws Exception {
        long account = newPlayer(1, 0, 0);
        String key = UUID.randomUUID().toString();
        parallel(4, i -> () -> post(ADMIN, "/admin/player/players/" + account + "/items", key, "{'itemId': 141, 'quantity': 5, 'reason': 'ticket 1234'}"));
        assertThat(get(account, "/me/inventory").text("items.0.quantity")).isEqualTo("5");
    }

    /** A mistake in a table is only an ERROR in the log. The shop goes on with the last good catalog. */
    @Test
    void aBrokenTableDoesNotStopTheShop() throws Exception {
        long account = newPlayer(1, 100, 0);
        db.update("UPDATE item_def SET attributes = '{\"exp\": -1}' WHERE code = 'EXP_BOX_S'");
        try {
            offers.readAgain();
            assertThat(buy(account, "MINE", "BLUE", 20).getStatus()).isEqualTo(200);
            assertThat(get(account, "/shop/catalog").getBody().at("/items/136/attributes/exp").asInt()).isEqualTo(500);
            assertThat(get(ADMIN, "/admin/player/offers").errorCode()).as("the log says which row it is").isEqualTo("INTERNAL_ERROR");
        } finally {
            db.update("UPDATE item_def SET attributes = '{\"exp\": 500}' WHERE code = 'EXP_BOX_S'");
        }
        assertThat(get(ADMIN, "/admin/player/offers").getStatus()).isEqualTo(200);
    }

    private String create(String fields) throws Exception {
        return post(ADMIN, "/admin/player/offers", "{" + fields + ", 'reason': 'only a test'}").errorCode();
    }

    private Answer items(long account, String itemCode, int quantity) throws Exception {
        return post(ADMIN, "/admin/player/players/" + account + "/items",
                "{'itemId': " + item(itemCode) + ", 'quantity': " + quantity + ", 'reason': 'ticket 1234'}");
    }
}
