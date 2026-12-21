package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.Settings;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

/** Gems: the player side and the admin side. */
@EnabledIf("io.tanio.player.TestDatabase#isAvailable")
class WalletApiTest extends ApiTest {

    @Autowired
    private Settings settings;

    @Test
    void convertRedToBlue() throws Exception {
        long account = newPlayer(1, 5, 30);
        assertThat(get(account, "/me/wallet").getBody().toString()).isEqualTo("{\"blue\":5,\"red\":30,\"bluePerRed\":10}");
        String key = UUID.randomUUID().toString();
        for (int i = 0; i < 2; i++) {
            assertThat(post(account, "/me/wallet/convert", key, "{'redAmount': 20, 'expectedBlue': 200}").getBody().toString())
                    .isEqualTo("{\"blue\":205,\"red\":10}");
        }
        assertThat(wallet(account)).isEqualTo("[205, 10]");
        assertThat(count("wallet_tx WHERE account_id = ? AND reason = 'CONVERT' AND ref_id = ?", account, key)).isEqualTo(2);
        assertThat(db.queryForObject("SELECT vip_points FROM player WHERE account_id = ?", Long.class, account)).as("converting isn't spending").isZero();
        assertThat(convert(account, 20, 200)).isEqualTo("SHOP_INSUFFICIENT_FUNDS");
        assertThat(convert(account, 5, 60)).isEqualTo("SHOP_PRICE_CHANGED");
        assertThat(convert(account, 0, 0)).isEqualTo("VALIDATION_FAILED");
        assertThat(convert(account, -5, -50)).isEqualTo("VALIDATION_FAILED");
        assertThat(convert(account, 1_000_001, 10_000_010)).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void anAdminCanSwitchConvertingOff() throws Exception {
        long account = newPlayer(1, 0, 30);
        setting("convert.red-to-blue", 0);
        try {
            assertThat(convert(account, 5, 0)).isEqualTo("WALLET_CONVERT_OFF");
            assertThat(wallet(account)).isEqualTo("[0, 30]");
        } finally {
            setting("convert.red-to-blue", 10);
        }
        assertThat(settings.getInt("convert.red-to-blue")).isEqualTo(10);
    }

    @Test
    void noStarsInsteadOfACrash() throws Exception {
        long account = newPlayer(1, 0, 0);
        setting("cannon.levels-per-star", 0);
        try {
            assertThat(get(account, "/me").text("cannon.stars")).isEqualTo("0");
        } finally {
            setting("cannon.levels-per-star", 16);
        }
    }

    @Test
    void historyInPages() throws Exception {
        long account = newPlayer(1, 0, 0);
        for (int i = 1; i <= 5; i++) {
            gems(account, "BLUE", i);
        }
        Answer first = get(account, "/me/wallet/history?limit=2");
        assertThat(deltas(first)).containsExactly(5L, 4L);
        Answer second = get(account, "/me/wallet/history?limit=2&cursor=" + first.text("nextCursor"));
        assertThat(deltas(second)).containsExactly(3L, 2L);
        Answer last = get(account, "/me/wallet/history?limit=2&cursor=" + second.text("nextCursor"));
        assertThat(deltas(last)).containsExactly(1L);
        assertThat(last.getBody().get("nextCursor").isNull()).isTrue();
        assertThat(get(newPlayer(1, 0, 0), "/me/wallet/history").getBody().get("items")).as("only the own history").isEmpty();
    }

    @Test
    void adminGivesAndTakesGems() throws Exception {
        long account = newPlayer(1, 100, 0);
        Answer given = gems(account, "BLUE", 50);
        assertThat(given.text("wallet.blue")).isEqualTo("150");
        assertThat(given.getBody()).as("the same object as the page of the player").isEqualTo(get(ADMIN, player(account)).getBody());
        assertThat(gems(account, "BLUE", -200).errorCode()).isEqualTo("SHOP_INSUFFICIENT_FUNDS");
        assertThat(gems(account, "BLUE", -150).text("wallet.blue")).isEqualTo("0");
        assertThat(gems(account, "BLUE", 0).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(gems(account, "BLUE", 1_000_001).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(gems(777, "BLUE", 5).errorCode()).isEqualTo("PLAYER_NOT_FOUND");
        assertThat(post(ADMIN, player(account) + "/gems", "{'currency': 'BLUE', 'amount': 5}").errorCode()).as("no reason").isEqualTo("VALIDATION_FAILED");
        assertThat(post(account, player(account) + "/gems", "{'currency': 'BLUE', 'amount': 5, 'reason': 'for me'}").errorCode()).isEqualTo("FORBIDDEN");

        JsonNode audit = get(ADMIN, "/admin/player/audit?targetType=ACCOUNT&targetId=" + account).getBody().get("items");
        assertThat(audit).as("a refused change isn't in the history").hasSize(2);
        assertThat(audit.at("/1/details").toString()).isEqualTo("{\"amount\":50,\"before\":{\"red\":0,\"blue\":100},\"currency\":\"BLUE\"}");
        JsonNode history = get(ADMIN, player(account) + "/wallet-history").getBody().get("items");
        assertThat(history.at("/1/refId").asText()).as("from the gems to the admin").isEqualTo(audit.at("/1/id").asText());
        assertThat(get(ADMIN, player(777) + "/wallet-history").errorCode()).isEqualTo("PLAYER_NOT_FOUND");
    }

    @Test
    void aDoubleClickGivesTheGemsOnce() throws Exception {
        long account = newPlayer(1, 0, 0);
        String key = UUID.randomUUID().toString();
        List<Answer> answers = parallel(4, i -> () -> post(ADMIN, player(account) + "/gems", key, "{'currency': 'RED', 'amount': 70, 'reason': 'ticket 1234'}"));
        assertThat(answers).allSatisfy(a -> assertThat(a.text("wallet.red")).isEqualTo("70"));
        assertThat(wallet(account)).isEqualTo("[0, 70]");
        assertThat(count("admin_audit WHERE target_id = ?", String.valueOf(account))).isEqualTo(1);
    }

    @Test
    void gemsOfABannedPlayerCanBeCorrected() throws Exception {
        long account = newPlayer(1, 500, 0);
        db.update("UPDATE player SET status = 'BANNED' WHERE account_id = ?", account);
        assertThat(gems(account, "BLUE", -500).text("wallet.blue")).isEqualTo("0");
    }

    @Test
    void searchPlayers() throws Exception {
        long a = newPlayer(1, 0, 0);
        long b = newPlayer(1, 0, 0);
        long c = newPlayer(1, 0, 0);
        db.update("UPDATE player SET nickname = 'Séarch_Me', tag = 42 WHERE account_id = ?", a);
        db.update("UPDATE player SET nickname = 'Search_Me', tag = 7 WHERE account_id = ?", b);
        db.update("UPDATE player SET nickname = 'SearchXMe2', tag = 42 WHERE account_id = ?", c);
        assertThat(found("search")).containsExactly(c, b, a);
        assertThat(found("SEARCH_")).as("_ is a normal character").containsExactly(b, a);
        assertThat(found("search_me#0042")).as("with the tag: exactly this name").containsExactly(a);
        assertThat(found("search_me#0043")).isEmpty();
        assertThat(found("%")).isEmpty();
        Answer page = get(ADMIN, "/admin/player/players?nickname=search&limit=1");
        assertThat(page.text("items.0.name")).isEqualTo("SearchXMe2#0042");
        assertThat(get(ADMIN, "/admin/player/players?nickname=search&limit=5&cursor=" + page.text("nextCursor")).getBody().get("items")).hasSize(2);
        assertThat(get(ADMIN, "/admin/player/players").getBody().get("items").size()).isGreaterThanOrEqualTo(3);
        assertThat(get(a, "/admin/player/players").errorCode()).isEqualTo("FORBIDDEN");
    }

    private List<Long> found(String nickname) throws Exception {
        List<Long> ids = new ArrayList<>();
        get(ADMIN, "/admin/player/players?nickname={name}", nickname).getBody().get("items").forEach(i -> ids.add(i.get("accountId").asLong()));
        return ids;
    }

    private String convert(long account, long red, long blue) throws Exception {
        return post(account, "/me/wallet/convert", "{'redAmount': " + red + ", 'expectedBlue': " + blue + "}").errorCode();
    }

    private Answer gems(long account, String currency, long amount) throws Exception {
        return post(ADMIN, player(account) + "/gems", "{'currency': '" + currency + "', 'amount': " + amount + ", 'reason': 'ticket 1234'}");
    }

    private void setting(String name, int value) throws Exception {
        assertThat(send(HttpMethod.PUT, ADMIN, "/admin/player/settings/" + name, null, "{'value': " + value + ", 'reason': 'only a test'}").getStatus()).isEqualTo(200);
    }

    private static String player(long account) {
        return "/admin/player/players/" + account;
    }

    private static List<Long> deltas(Answer page) {
        List<Long> result = new ArrayList<>();
        page.getBody().get("items").forEach(i -> result.add(i.get("delta").asLong()));
        return result;
    }
}
