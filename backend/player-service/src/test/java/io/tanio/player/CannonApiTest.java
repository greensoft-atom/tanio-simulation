package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

@EnabledIf("io.tanio.player.TestDatabase#isAvailable")
class CannonApiTest extends ApiTest {

    private static final String BLUE_100 = "{'currency': 'BLUE', 'expectedPrice': 100}";

    @Test
    void theUpgradePage() throws Exception {
        long account = newPlayer(12, 0, 0);
        Answer page = get(account, "/me/features");
        assertThat(page.text("grade")).isEqualTo("3");
        assertThat(page.text("freeFeaturePoints")).isEqualTo("9");
        assertThat(page.getBody().get("features")).hasSize(8);
        assertThat(page.getBody().at("/features/7").toString()).isEqualTo("{\"feature\":7,\"level\":0,\"bonusPct\":0,"
                + "\"next\":{\"level\":1,\"requiredGrade\":1,\"priceBlue\":100,\"priceRed\":10,\"bonusPct\":2}}");
        assertThat(get(888, "/me/features").errorCode()).isEqualTo("PLAYER_NOT_FOUND");
    }

    @Test
    void upgradeWithBlueAndThenWithRed() throws Exception {
        long account = newPlayer(12, 150, 25);
        Answer first = post(account, "/me/features/5/upgrade", BLUE_100);
        assertThat(first.getStatus()).isEqualTo(200);
        assertThat(first.text("cannon.features.5.level")).isEqualTo("1");
        assertThat(first.text("cannon.features.5.bonusPct")).isEqualTo("2");
        assertThat(first.text("cannon.freeFeaturePoints")).isEqualTo("8");
        assertThat(first.getBody().get("wallet").toString()).isEqualTo("{\"blue\":50,\"red\":25}");

        Answer second = post(account, "/me/features/5/upgrade", "{'currency': 'RED', 'expectedPrice': 20}");
        assertThat(second.text("cannon.features.5.level")).isEqualTo("2");
        assertThat(second.text("cannon.level")).isEqualTo("2");
        assertThat(wallet(account)).isEqualTo("[50, 5]");
        assertThat(get(account, "/me").text("cannon.level")).isEqualTo("2");
        assertThat(db.queryForObject("SELECT vip_points FROM player WHERE account_id = ?", Long.class, account)).as("100 + 10 x 20").isEqualTo(300);

        JsonNode history = get(account, "/me/wallet/history").getBody().get("items");
        assertThat(history).hasSize(2);
        assertThat(history.at("/0/refId").asText()).isEqualTo("5:2");
        assertThat(history.at("/0/delta").asLong()).isEqualTo(-20);
        assertThat(history.at("/1/reason").asText()).isEqualTo("FEATURE_UPGRADE");
        assertThat(history.at("/1/balanceAfter").asLong()).isEqualTo(50);
    }

    @Test
    void refusals() throws Exception {
        long account = newPlayer(1, 1000, 0);
        String path = "/me/features/0/upgrade";
        assertThat(post(account, path, BLUE_100).errorCode()).as("level 1 has no point yet").isEqualTo("FEATURE_NO_POINT");
        db.update("UPDATE player SET level = 3 WHERE account_id = ?", account);
        assertThat(post(account, path, "{'currency': 'BLUE', 'expectedPrice': 90}").errorCode()).isEqualTo("SHOP_PRICE_CHANGED");
        assertThat(post(account, path, "{'currency': 'RED', 'expectedPrice': 10}").errorCode()).isEqualTo("SHOP_INSUFFICIENT_FUNDS");
        assertThat(post(account, "/me/features/8/upgrade", BLUE_100).errorCode()).isEqualTo("FEATURE_NOT_FOUND");
        assertThat(post(account, "/me/features/-1/upgrade", BLUE_100).errorCode()).isEqualTo("FEATURE_NOT_FOUND");
        assertThat(post(account, path, "{'currency': 'GREEN', 'expectedPrice': 10}").errorCode()).isEqualTo("BAD_REQUEST");
        assertThat(post(account, path, "{'currency': 'BLUE'}").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(post(account, path, null, BLUE_100).errorCode()).as("no Idempotency-Key").isEqualTo("VALIDATION_FAILED");
        assertThat(post(account, path, "short", BLUE_100).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(wallet(account)).isEqualTo("[1000, 0]");
        assertThat(count("wallet_tx WHERE account_id = ?", account)).isZero();
        assertThat(count("idempotent_request WHERE account_id = ?", account)).as("a refusal isn't stored").isZero();

        assertThat(post(account, path, BLUE_100).getStatus()).isEqualTo(200);
        assertThat(post(account, path, "{'currency': 'BLUE', 'expectedPrice': 200}").errorCode()).isEqualTo("FEATURE_GRADE_TOO_LOW");
        db.update("UPDATE player SET level = 100 WHERE account_id = ?", account);
        db.update("UPDATE player_feature SET level = 10 WHERE account_id = ?", account);
        assertThat(post(account, path, "{'currency': 'BLUE', 'expectedPrice': 1100}").errorCode()).isEqualTo("FEATURE_MAX_LEVEL");
        assertThat(get(account, "/me/features").getBody().at("/features/0/next").isNull()).isTrue();
    }

    @Test
    void theSameKeyGivesTheFirstAnswer() throws Exception {
        long account = newPlayer(12, 1000, 0);
        String key = UUID.randomUUID().toString();
        Answer first = post(account, "/me/features/2/upgrade", key, BLUE_100);
        Answer repeat = post(account, "/me/features/2/upgrade", key, BLUE_100);
        assertThat(repeat).isEqualTo(first);
        assertThat(wallet(account)).isEqualTo("[900, 0]");
        assertThat(post(account, "/me/features/3/upgrade", key, BLUE_100).errorCode()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(post(account, "/me/features/2/upgrade", key, "{'currency': 'BLUE', 'expectedPrice': 200}").errorCode()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        long other = newPlayer(12, 1000, 0);
        assertThat(post(other, "/me/features/2/upgrade", key, BLUE_100).getStatus()).as("every player has own keys").isEqualTo(200);
        assertThat(wallet(other)).isEqualTo("[900, 0]");
    }

    @Test
    void afterARefusalTheSameKeyWorks() throws Exception {
        long account = newPlayer(12, 0, 0);
        String key = UUID.randomUUID().toString();
        assertThat(post(account, "/me/features/2/upgrade", key, BLUE_100).errorCode()).isEqualTo("SHOP_INSUFFICIENT_FUNDS");
        db.update("UPDATE wallet SET balance = 100 WHERE account_id = ?", account);
        assertThat(post(account, "/me/features/2/upgrade", key, BLUE_100).getStatus()).isEqualTo(200);
    }

    @Test
    void theSameRequestTenTimesAtOnce() throws Exception {
        for (int round = 0; round < 10; round++) {
            long account = newPlayer(12, 1000, 0);
            String key = UUID.randomUUID().toString();
            List<Answer> answers = parallel(10, i -> () -> post(account, "/me/features/4/upgrade", key, BLUE_100));
            assertThat(answers).allSatisfy(a -> assertThat(a).isEqualTo(answers.get(0)));
            assertThat(answers.get(0).getStatus()).isEqualTo(200);
            assertThat(wallet(account)).isEqualTo("[900, 0]");
        }
    }

    /** Gems for exactly 3 upgrades, 8 different wishes at the same moment. */
    @Test
    void nobodySpendsMoreThanTheyHave() throws Exception {
        for (int round = 0; round < 10; round++) {
            long account = newPlayer(12, 350, 0);
            List<Answer> answers = parallel(8, i -> () -> post(account, "/me/features/" + i + "/upgrade", BLUE_100));
            assertThat(answers.stream().filter(a -> a.getStatus() == 200)).hasSize(3);
            assertThat(answers.stream().filter(a -> a.errorCode().equals("SHOP_INSUFFICIENT_FUNDS"))).hasSize(5);
            assertThat(wallet(account)).isEqualTo("[50, 0]");
            assertThat(get(account, "/me").text("cannon.level")).isEqualTo("3");
        }
    }

    @Test
    void spendingGivesVip() throws Exception {
        long account = newPlayer(100, 100_000, 0);
        db.update("UPDATE player SET vip_points = 1950 WHERE account_id = ?", account);
        assertThat(post(account, "/me/features/0/upgrade", BLUE_100).text("vipLevel")).isEqualTo("1");
        assertThat(db.queryForObject("SELECT profile_version FROM player WHERE account_id = ?", Long.class, account)).as("others see it").isEqualTo(2);
        assertThat(post(account, "/me/features/1/upgrade", BLUE_100).text("vipLevel")).isEqualTo("1");
        assertThat(db.queryForObject("SELECT profile_version FROM player WHERE account_id = ?", Long.class, account)).isEqualTo(2);
    }

    /** All 80 upgrades of a level 100 player: 44,000 blue gems and all points (progression.md 4.1). */
    @Test
    void theWholeCannon() throws Exception {
        long account = newPlayer(100, 44_000, 0);
        for (int level = 1; level <= 10; level++) {
            for (int feature = 0; feature < 8; feature++) {
                assertThat(post(account, "/me/features/" + feature + "/upgrade", "{'currency': 'BLUE', 'expectedPrice': " + 100 * level + "}").getStatus()).isEqualTo(200);
            }
        }
        Answer page = get(account, "/me/features");
        assertThat(page.text("level")).isEqualTo("80");
        assertThat(page.text("stars")).isEqualTo("5");
        assertThat(page.text("freeFeaturePoints")).isEqualTo("0");
        assertThat(page.text("features.3.bonusPct")).isEqualTo("20");
        assertThat(wallet(account)).isEqualTo("[0, 0]");
        assertThat(count("wallet_tx WHERE account_id = ?", account)).isEqualTo(80);
    }
}
