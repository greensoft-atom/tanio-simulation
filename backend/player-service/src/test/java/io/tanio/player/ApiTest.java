package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import io.tanio.test.Answer;
import io.tanio.test.ServiceTest;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Base of the tests of this service: requests as any player or as an admin, without a real access token. */
abstract class ApiTest extends ServiceTest {

    static final long ADMIN = 999_999;
    private static final AtomicLong NEXT_ACCOUNT = new AtomicLong(1000);

    /** @param values for places like {name} in the path; they're written correctly for a URL */
    Answer get(long account, String path, Object... values) throws Exception {
        return send(HttpMethod.GET, account, path, null, null, values);
    }

    /** With a new Idempotency-Key. */
    Answer post(long account, String path, String body) throws Exception {
        return post(account, path, UUID.randomUUID().toString(), body);
    }

    Answer post(long account, String path, String key, String body, Object... values) throws Exception {
        return send(HttpMethod.POST, account, path, key, body, values);
    }

    Answer put(long account, String path, String body) throws Exception {
        return send(HttpMethod.PUT, account, path, null, body);
    }

    private Answer send(HttpMethod method, long account, String path, String key, String body, Object... values) throws Exception {
        MockHttpServletRequestBuilder request = request(method, "/api/v1" + path, values).with(jwt().jwt(t -> t.subject(String.valueOf(account)))
                .authorities(new SimpleGrantedAuthority(account == ADMIN ? "ROLE_ADMIN" : "ROLE_PLAYER")));
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return send(request, body);
    }

    long newPlayer(int level, long blue, long red) throws Exception {
        long account = NEXT_ACCOUNT.incrementAndGet();
        assertThat(get(account, "/me").getStatus()).isEqualTo(200);
        db.update("UPDATE player SET level = ? WHERE account_id = ?", level, account);
        db.update("UPDATE wallet SET balance = IF(currency = 'BLUE', ?, ?) WHERE account_id = ?", blue, red, account);
        return account;
    }

    /** The balances: [blue, red]. */
    String wallet(long account) {
        return db.queryForList("SELECT balance FROM wallet WHERE account_id = ? ORDER BY currency", Long.class, account).toString();
    }

    /** One number of the row of the player. */
    long player(String column, long account) {
        return db.queryForObject("SELECT " + column + " FROM player WHERE account_id = ?", Long.class, account);
    }

    /** Buys the offer that seed.sql has for this item. */
    Answer buy(long account, String itemCode, String currency, long price) throws Exception {
        return post(account, "/shop/purchase", body(offer(itemCode), currency, price));
    }

    static String body(long offer, String currency, long price) {
        return "{'offerId': " + offer + ", 'currency': '" + currency + "', 'expectedPrice': " + price + "}";
    }

    long offer(String itemCode) {
        return db.queryForObject("SELECT MIN(id) FROM shop_offer WHERE item_def_id = ?", Long.class, item(itemCode));
    }

    long item(String itemCode) {
        return db.queryForObject("SELECT id FROM item_def WHERE code = ?", Long.class, itemCode);
    }

    /** An admin puts something on sale. Works at once. */
    long newOffer(String itemCode, String fields) throws Exception {
        Answer answer = post(ADMIN, "/admin/player/offers", "{'itemId': " + item(itemCode) + ", " + fields + ", 'reason': 'only a test'}");
        assertThat(answer.getStatus()).as(answer.getBody().toString()).isEqualTo(200);
        return answer.at("id").asLong();
    }

    void switchOff(long offer, String itemCode) throws Exception {
        assertThat(put(ADMIN, "/admin/player/offers/" + offer, "{'itemId': " + item(itemCode) + ", 'priceRed': 1, 'enabled': false, 'reason': 'only a test'}")
                .getStatus()).isEqualTo(200);
    }

    /** An admin changes a number of the table setting. */
    void setting(String name, int value) throws Exception {
        assertThat(put(ADMIN, "/admin/player/settings/" + name, "{'value': " + value + ", 'reason': 'only a test'}").getStatus()).isEqualTo(200);
    }
}
