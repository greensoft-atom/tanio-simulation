package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.test.Answer;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** The shop as a player sees it: catalog, buying every kind of item, inventory and loadout. */
class ShopApiTest extends ApiTest {

    @Test
    void theCatalog() throws Exception {
        long account = newPlayer(1, 0, 0);
        JsonNode catalog = get(account, "/shop/catalog").getBody();
        assertThat(catalog.get("items").size()).isGreaterThanOrEqualTo(143);
        assertThat(catalog.at("/items/140").toString()).isEqualTo("{\"id\":141,\"category\":\"EQUIPMENT\",\"code\":\"MINE\","
                + "\"name\":{\"en\":\"Mine\",\"ko\":\"지뢰\"},\"attributes\":null,\"requiredLevel\":1,\"enabled\":true}");
        assertThat(catalog.at("/items/136/attributes").toString()).isEqualTo("{\"exp\":500}");
        assertThat(catalog.at("/offers/0").toString()).isEqualTo("{\"id\":1,\"itemId\":2,\"quantity\":1,\"priceBlue\":300,\"priceRed\":null,"
                + "\"discountPct\":0,\"startsAt\":null,\"endsAt\":null,\"limitPerAccount\":null,\"sort\":2,\"enabled\":true}");
    }

    @Test
    void theCatalogIsSentOnlyIfItChanged() throws Exception {
        MockHttpServletResponse first = catalogAnswer(null);
        String tag = first.getHeader(HttpHeaders.ETAG);
        assertThat(tag).hasSizeGreaterThan(60);
        MockHttpServletResponse second = catalogAnswer(tag);
        assertThat(second.getStatus()).isEqualTo(304);
        assertThat(second.getContentLength()).isZero();
        assertThat(catalogAnswer("W/" + tag).getStatus()).as("nginx writes it like this when it compresses").isEqualTo(304);

        long offer = newOffer("MINE", "'priceBlue': 19, 'quantity': 3");
        assertThat(catalogAnswer(tag).getStatus()).isEqualTo(200);
        switchOff(offer, "MINE");
        assertThat(catalogAnswer(tag).getStatus()).isEqualTo(304);
    }

    @Test
    void buyEquipment() throws Exception {
        long account = newPlayer(1, 100, 10);
        Answer first = buy(account, "MINE", "BLUE", 20);
        assertThat(first.getBody().toString()).isEqualTo("{\"purchaseId\":" + first.text("purchaseId") + ",\"received\":{\"items\":[{\"itemId\":141,"
                + "\"quantity\":1,\"owned\":1}],\"tankClasses\":[],\"exp\":0,\"blue\":0,\"red\":0},\"wallet\":{\"blue\":80,\"red\":10},\"vipLevel\":0,"
                + "\"level\":{\"level\":1,\"grade\":1,\"exp\":0,\"expToNext\":100,\"freeFeaturePoints\":0,\"freeClassChoices\":1}}");
        assertThat(buy(account, "MINE", "RED", 2).text("received.items.0.owned")).isEqualTo("2");
        assertThat(wallet(account)).isEqualTo("[80, 8]");
        assertThat(player("vip_points", account)).as("20 + 10 x 2").isEqualTo(40);
        assertThat(get(account, "/me/inventory").getBody().toString())
                .isEqualTo("{\"items\":[{\"itemId\":141,\"quantity\":2}],\"limitedOffersBought\":{},\"expBoxesLeftToday\":null}");
        JsonNode history = get(account, "/me/wallet/history").getBody().get("items");
        assertThat(history.at("/1/reason").asText()).isEqualTo("PURCHASE");
        assertThat(history.at("/1/refId").asText()).isEqualTo(first.text("purchaseId"));
        assertThat(player("profile_version", account)).as("nobody else sees it").isEqualTo(1);
    }

    @Test
    void refusalsCostNothing() throws Exception {
        long account = newPlayer(4, 250, 0);
        assertThat(buy(account, "SHAPE_BLUE", "BLUE", 300).errorCode()).isEqualTo("SHOP_LEVEL_TOO_LOW");
        assertThat(buy(account, "SKIN_Fire", "BLUE", 200).errorCode()).isEqualTo("SHOP_PRICE_CHANGED");
        assertThat(buy(account, "SKIN_Fire", "RED", 250).errorCode()).isEqualTo("SHOP_WRONG_CURRENCY");
        assertThat(buy(account, "SKIN_Top", "BLUE", 400).errorCode()).isEqualTo("SHOP_INSUFFICIENT_FUNDS");
        assertThat(post(account, "/shop/purchase", "{'offerId': 99999, 'currency': 'BLUE', 'expectedPrice': 1}").errorCode()).isEqualTo("SHOP_OFFER_NOT_FOUND");
        assertThat(post(account, "/shop/purchase", "{'currency': 'BLUE', 'expectedPrice': 1}").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(post(account, "/shop/purchase", null, "{'offerId': 1, 'currency': 'BLUE', 'expectedPrice': 1}").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(buy(888, "MINE", "BLUE", 20).errorCode()).isEqualTo("PLAYER_NOT_FOUND");
        db.update("UPDATE player SET status = 'BANNED' WHERE account_id = ?", account);
        assertThat(buy(account, "MINE", "BLUE", 20).errorCode()).isEqualTo("AUTH_BANNED");
        assertThat(wallet(account)).isEqualTo("[250, 0]");
        assertThat(count("purchase WHERE account_id = ?", account)).isZero();
        assertThat(count("inventory WHERE account_id = ?", account)).isZero();
        assertThat(count("wallet_tx WHERE account_id = ?", account)).isZero();
    }

    @Test
    void aLookIsBoughtOnce() throws Exception {
        long account = newPlayer(5, 1000, 0);
        assertThat(buy(account, "SHAPE_BLUE", "BLUE", 300).getStatus()).isEqualTo(200);
        assertThat(buy(account, "SHAPE_BLUE", "BLUE", 300).errorCode()).isEqualTo("SHOP_ALREADY_OWNED");
        assertThat(wallet(account)).isEqualTo("[700, 0]");
    }

    /** Ten taps on the button, each with its own key. */
    @Test
    void parallelPurchasesOfTheSameLook() throws Exception {
        for (int round = 0; round < 10; round++) {
            long account = newPlayer(5, 5000, 0);
            List<Answer> answers = parallel(10, i -> () -> buy(account, "SHAPE_BLUE", "BLUE", 300));
            assertThat(answers.stream().filter(a -> a.getStatus() == 200)).hasSize(1);
            assertThat(answers.stream().filter(a -> a.errorCode().equals("SHOP_ALREADY_OWNED"))).hasSize(9);
            assertThat(wallet(account)).isEqualTo("[4700, 0]");
        }
    }

    @Test
    void theSameKeyBuysOnce() throws Exception {
        long account = newPlayer(1, 100, 0);
        String key = UUID.randomUUID().toString();
        String body = body(offer("MINE"), "BLUE", 20);
        List<Answer> answers = parallel(6, i -> () -> post(account, "/shop/purchase", key, body));
        assertThat(answers).allSatisfy(a -> assertThat(a).isEqualTo(answers.get(0)));
        assertThat(answers.get(0).getStatus()).isEqualTo(200);
        assertThat(wallet(account)).isEqualTo("[80, 0]");
    }

    @Test
    void anOfferWithALimitPerAccount() throws Exception {
        long offer = newOffer("MINE", "'priceBlue': 10, 'quantity': 5, 'limitPerAccount': 2, 'discountPct': 90");
        try {
            for (int round = 0; round < 5; round++) {
                long account = newPlayer(1, 1000, 0);
                List<Answer> answers = parallel(8, i -> () -> post(account, "/shop/purchase", body(offer, "BLUE", 10)));
                assertThat(answers.stream().filter(a -> a.getStatus() == 200)).hasSize(2);
                assertThat(answers.stream().filter(a -> a.errorCode().equals("SHOP_LIMIT_REACHED"))).hasSize(6);
                assertThat(wallet(account)).isEqualTo("[980, 0]");
                Answer inventory = get(account, "/me/inventory");
                assertThat(inventory.text("items.0.quantity")).isEqualTo("10");
                assertThat(inventory.text("limitedOffersBought." + offer)).isEqualTo("2");
            }
        } finally {
            switchOff(offer, "MINE");
        }
    }

    @Test
    void anOfferWithATime() throws Exception {
        long account = newPlayer(1, 100, 0);
        long offer = newOffer("MINE", "'priceBlue': 10, 'startsAt': '" + clock.instant().plus(Duration.ofHours(1))
                + "', 'endsAt': '" + clock.instant().plus(Duration.ofHours(3)) + "'");
        assertThat(post(account, "/shop/purchase", body(offer, "BLUE", 10)).errorCode()).as("too early").isEqualTo("SHOP_OFFER_NOT_FOUND");
        assertThat(isInCatalog(account, offer)).isFalse();
        clock.goForward(Duration.ofHours(2));
        assertThat(isInCatalog(account, offer)).isTrue();
        assertThat(post(account, "/shop/purchase", body(offer, "BLUE", 10)).getStatus()).isEqualTo(200);
        clock.goForward(Duration.ofHours(1));
        assertThat(post(account, "/shop/purchase", body(offer, "BLUE", 10)).errorCode()).as("over").isEqualTo("SHOP_OFFER_NOT_FOUND");
    }

    @Test
    void anExpBoxRaisesTheLevel() throws Exception {
        long account = newPlayer(1, 0, 130);
        Answer answer = buy(account, "EXP_BOX_L", "RED", 130);
        assertThat(answer.getBody().get("level").toString()).as("6,000 exp: level 12 needs 5,500, 13 needs 6,480")
                .isEqualTo("{\"level\":12,\"grade\":3,\"exp\":500,\"expToNext\":980,\"freeFeaturePoints\":9,\"freeClassChoices\":1}");
        assertThat(answer.getBody().get("received").toString()).as("with the gifts of the grades 2 and 3")
                .isEqualTo("{\"items\":[],\"tankClasses\":[],\"exp\":6000,\"blue\":250,\"red\":0}");
        assertThat(answer.text("wallet.blue")).isEqualTo("250");
        assertThat(get(account, "/me").text("level")).isEqualTo("12");
        assertThat(player("total_exp", account)).isEqualTo(6000);
        assertThat(player("profile_version", account)).as("others see the level").isEqualTo(2);
        assertThat(db.queryForList("SELECT ref_id FROM wallet_tx WHERE account_id = ? AND reason = 'LEVEL_REWARD' ORDER BY id", String.class, account))
                .containsExactly("6", "11");
        assertThat(get(account, "/me/inventory").getBody().get("items")).as("the box was opened").isEmpty();
    }

    @Test
    void theGiftOfTheBoxCannotPayForTheBox() throws Exception {
        long account = newPlayer(5, 499, 0);
        db.update("UPDATE player SET exp = 400 WHERE account_id = ?", account);
        assertThat(buy(account, "EXP_BOX_M", "BLUE", 500).errorCode()).isEqualTo("SHOP_INSUFFICIENT_FUNDS");
        assertThat(player("level", account)).isEqualTo(5);
    }

    @Test
    void theHighestLevel() throws Exception {
        long account = newPlayer(99, 1000, 0);
        db.update("UPDATE player SET exp = 7900 WHERE account_id = ?", account);
        Answer answer = buy(account, "EXP_BOX_M", "BLUE", 500);
        assertThat(answer.getBody().get("level").toString()).startsWith("{\"level\":100,\"grade\":20,\"exp\":0,\"expToNext\":0,");
        assertThat(buy(account, "EXP_BOX_M", "BLUE", 500).text("level.level")).isEqualTo("100");
        assertThat(player("total_exp", account)).as("still counts for the board").isEqualTo(4000);
    }

    @Test
    void theDailyLimitOfExpBoxes() throws Exception {
        long account = newPlayer(1, 10_000, 0);
        assertThat(buy(account, "EXP_BOX_S", "BLUE", 150).getStatus()).as("counts, although there's no limit yet").isEqualTo(200);
        setting("exp-box.daily-limit", 3);
        try {
            assertThat(get(account, "/me/inventory").text("expBoxesLeftToday")).isEqualTo("2");
            List<Answer> answers = parallel(6, i -> () -> buy(account, "EXP_BOX_S", "BLUE", 150));
            assertThat(answers.stream().filter(a -> a.getStatus() == 200)).hasSize(2);
            assertThat(answers.stream().filter(a -> a.errorCode().equals("SHOP_DAILY_LIMIT"))).hasSize(4);
            assertThat(get(account, "/me/inventory").text("expBoxesLeftToday")).isEqualTo("0");
            assertThat(buy(account, "MINE", "BLUE", 20).getStatus()).as("only for exp boxes").isEqualTo(200);
            clock.goForward(Duration.ofDays(1));
            assertThat(buy(account, "EXP_BOX_S", "BLUE", 150).getStatus()).as("a new day").isEqualTo(200);
            assertThat(db.queryForList("SELECT exp_boxes FROM player_daily WHERE account_id = ? ORDER BY game_day", Integer.class, account))
                    .containsExactly(3, 1);
            assertThat(db.queryForObject("SELECT CAST(MAX(game_day) AS CHAR) FROM player_daily WHERE account_id = ?", String.class, account))
                    .as("the day isn't moved by the time zone of this computer").isEqualTo(clock.instant().toString().substring(0, 10));
        } finally {
            setting("exp-box.daily-limit", 0);
        }
    }

    @Test
    void aTankClassNeedsItsParent() throws Exception {
        long account = newPlayer(20, 10_000, 0);
        assertThat(buy(account, "CLASS_HexaCanon", "BLUE", 3000).errorCode()).isEqualTo("CLASS_PARENT_MISSING");
        Answer parent = buy(account, "CLASS_DoubleFlankCanon", "BLUE", 1500);
        assertThat(parent.text("received.tankClasses.0")).isEqualTo("DoubleFlankCanon");
        assertThat(parent.text("level.freeClassChoices")).as("a purchase doesn't use a choice").isEqualTo("2");
        assertThat(buy(account, "CLASS_DoubleFlankCanon", "BLUE", 1500).errorCode()).isEqualTo("CLASS_ALREADY_UNLOCKED");
        assertThat(buy(account, "CLASS_HexaCanon", "BLUE", 3000).getStatus()).isEqualTo(200);
        assertThat(wallet(account)).isEqualTo("[5500, 0]");
        assertThat(get(account, "/me/tank-classes").getBody().get("unlocked").toString()).contains("\"DoubleFlankCanon\"").contains("\"HexaCanon\"");
    }

    @Test
    void aPackage() throws Exception {
        db.update("INSERT INTO item_def (category, code, name, attributes, stackable, required_level) VALUES ('PACKAGE', 'STARTER', '{\"en\": \"Starter\"}',"
                + " '{\"blue\": 500, \"exp\": 100, \"items\": [{\"code\": \"MINE\", \"qty\": 5}, {\"code\": \"SKIN_Fire\", \"qty\": 1},"
                + " {\"code\": \"EXP_BOX_S\", \"qty\": 1}, {\"code\": \"CLASS_Hunter\", \"qty\": 1}, {\"code\": \"CLASS_DualHunter\", \"qty\": 1}]}', FALSE, 20)");
        long offer = newOffer("STARTER", "'priceRed': 60");
        long account = newPlayer(20, 0, 100);
        Answer answer = post(account, "/shop/purchase", body(offer, "RED", 60));
        assertThat(answer.getBody().get("received").toString()).isEqualTo("{\"items\":[{\"itemId\":141,\"quantity\":5,\"owned\":5},"
                + "{\"itemId\":70,\"quantity\":1,\"owned\":1}],\"tankClasses\":[\"Hunter\",\"DualHunter\"],\"exp\":600,\"blue\":500,\"red\":0}");
        assertThat(wallet(account)).isEqualTo("[500, 40]");
        assertThat(player("exp", account)).isEqualTo(600);
        assertThat(player("vip_points", account)).as("only what was spent").isEqualTo(600);
        assertThat(db.queryForObject("SELECT exp_boxes FROM player_daily WHERE account_id = ?", Integer.class, account))
                .as("the box inside counts for the daily limit").isEqualTo(1);
        db.update("UPDATE wallet SET balance = 100 WHERE account_id = ?", account);
        assertThat(post(account, "/shop/purchase", body(offer, "RED", 60)).errorCode()).as("the skin is owned").isEqualTo("SHOP_ALREADY_OWNED");
        assertThat(wallet(account)).isEqualTo("[100, 100]");
        switchOff(offer, "STARTER");
    }

    @Test
    void dressUp() throws Exception {
        long account = newPlayer(5, 1000, 0);
        buy(account, "SHAPE_BLUE", "BLUE", 300);
        buy(account, "AVATAR_Fire", "BLUE", 100);
        String full = "{'avatarId': 20, 'cannonShapeId': 2, 'skinId': null, 'slots': [141, null, 143, null]}";
        Answer loadout = put(account, "/me/loadout", full);
        assertThat(loadout.getBody().toString()).isEqualTo("{\"avatarId\":20,\"cannonShapeId\":2,\"skinId\":null,\"slots\":[141,null,143,null]}");
        assertThat(get(account, "/me").getBody().get("loadout")).isEqualTo(loadout.getBody());
        assertThat(player("profile_version", account)).isEqualTo(2);
        put(account, "/me/loadout", full.replace("143", "142"));
        assertThat(player("profile_version", account)).as("others don't see the slots").isEqualTo(2);
        put(account, "/me/loadout", "{'slots': [null, null, null, null]}");
        assertThat(get(account, "/me").getBody().get("loadout").toString())
                .isEqualTo("{\"avatarId\":null,\"cannonShapeId\":null,\"skinId\":null,\"slots\":[null,null,null,null]}");
        assertThat(player("profile_version", account)).isEqualTo(3);
    }

    @Test
    void wrongLoadouts() throws Exception {
        long account = newPlayer(5, 1000, 0);
        buy(account, "AVATAR_Fire", "BLUE", 100);
        assertThat(look(account, "'avatarId': 21")).isEqualTo("ITEM_NOT_OWNED");
        assertThat(look(account, "'skinId': 20")).as("an avatar isn't a skin").isEqualTo("LOADOUT_WRONG_ITEM");
        assertThat(look(account, "'avatarId': 99999")).isEqualTo("LOADOUT_WRONG_ITEM");
        assertThat(put(account, "/me/loadout", "{'slots': [20, null, null, null]}").errorCode()).isEqualTo("LOADOUT_WRONG_ITEM");
        assertThat(put(account, "/me/loadout", "{'slots': [141, 141, null, null]}").errorCode()).isEqualTo("LOADOUT_WRONG_ITEM");
        assertThat(put(account, "/me/loadout", "{'slots': [141]}").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(put(account, "/me/loadout", "{'avatarId': 20}").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(count("loadout WHERE account_id = ? AND avatar_item_id IS NULL AND slot1_item_id IS NULL", account)).isEqualTo(1);
        db.update("UPDATE player SET status = 'BANNED' WHERE account_id = ?", account);
        assertThat(look(account, "'avatarId': 20")).isEqualTo("AUTH_BANNED");
    }

    private String look(long account, String look) throws Exception {
        return put(account, "/me/loadout", "{" + look + ", 'slots': [null, null, null, null]}").errorCode();
    }

    private MockHttpServletResponse catalogAnswer(String knownTag) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.get("/api/v1/shop/catalog").with(SecurityMockMvcRequestPostProcessors.jwt());
        if (knownTag != null) {
            request.header(HttpHeaders.IF_NONE_MATCH, knownTag);
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    private boolean isInCatalog(long account, long offer) throws Exception {
        for (JsonNode node : get(account, "/shop/catalog").getBody().get("offers")) {
            if (node.get("id").asLong() == offer) {
                return true;
            }
        }
        return false;
    }
}
