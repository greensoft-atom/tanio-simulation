package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.test.Answer;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** What an admin does with orders: find them, read the messages, decide about an order in REVIEW. */
class AdminPaymentApiTest extends ApiTest {

    private static final String ORDERS = "/admin/player/payments/orders";

    @Test
    void findOrders() throws Exception {
        long account = newPlayer(1, 0, 0);
        long first = newOrder(account, 1);
        long second = newOrder(account, 1);
        post(account, "/payments/orders/" + first + "/confirm", null);
        JsonNode all = get(ADMIN, ORDERS + "?accountId=" + account).getBody();
        assertThat(all.get("items").findValuesAsText("id")).containsExactly(String.valueOf(second), String.valueOf(first));
        assertThat(get(ADMIN, ORDERS + "?accountId=" + account + "&status=PAID").getBody().get("items").findValuesAsText("id"))
                .containsExactly(String.valueOf(first));
        JsonNode page = get(ADMIN, ORDERS + "?accountId=" + account + "&limit=1").getBody();
        assertThat(page.get("items").findValuesAsText("id")).containsExactly(String.valueOf(second));
        assertThat(get(ADMIN, ORDERS + "?accountId=" + account + "&limit=1&cursor=" + page.get("nextCursor").asLong()).getBody()
                .get("items").findValuesAsText("id")).containsExactly(String.valueOf(first));
        assertThat(get(ADMIN, ORDERS + "?status=MAYBE").errorCode()).isEqualTo("VALIDATION_FAILED");

        JsonNode details = get(ADMIN, ORDERS + "/" + first).getBody();
        assertThat(details.at("/order/status").asText()).isEqualTo("PAID");
        assertThat(details.at("/messages/0/source").asText() + " " + details.at("/messages/0/outcome").asText()).isEqualTo("CONFIRM CREDITED");
        assertThat(details.at("/messages/0/payload/paymentTxId").asText()).isEqualTo(TestPaymentGateway.txId(first));
        assertThat(get(ADMIN, ORDERS + "/99999999").errorCode()).isEqualTo("PAYMENT_ORDER_NOT_FOUND");
        assertThat(get(account, ORDERS).errorCode()).isEqualTo("FORBIDDEN");
    }

    @Test
    void acceptAnotherAmount() throws Exception {
        long account = newPlayer(1, 0, 0);
        long id = inReview(account);
        String key = UUID.randomUUID().toString();
        Answer accepted = accept(id, key);
        assertThat(accepted.text("order.status")).isEqualTo("PAID");
        assertThat(accept(id, key)).as("a double click").isEqualTo(accepted);
        assertThat(accept(id, UUID.randomUUID().toString()).errorCode()).isEqualTo("PAYMENT_WRONG_STATUS");
        assertThat(wallet(account)).isEqualTo("[1200, 0]");
        assertThat(get(ADMIN, "/admin/player/audit?targetType=ORDER&targetId=" + id).getBody().at("/items/0/action").asText())
                .isEqualTo("PAYMENT_ACCEPT");
        assertThat(callbackPaid(id, 99).text("outcome")).as("the same message again").isEqualTo("ALREADY_DONE");
    }

    @Test
    void refuseAnotherAmount() throws Exception {
        long account = newPlayer(1, 0, 0);
        long id = inReview(account);
        assertThat(post(ADMIN, ORDERS + "/" + id + "/refuse", "{}").errorCode()).as("no reason").isEqualTo("VALIDATION_FAILED");
        Answer refused = post(ADMIN, ORDERS + "/" + id + "/refuse", "{'reason': 'ticket 77: money back'}");
        assertThat(refused.text("order.status")).isEqualTo("REFUSED");
        assertThat(refused.text("order.statusNote")).isEqualTo("Refused by an admin: ticket 77: money back");
        assertThat(post(ADMIN, ORDERS + "/" + id + "/refuse", "{'reason': 'again'}").errorCode()).isEqualTo("PAYMENT_WRONG_STATUS");
        assertThat(accept(id, UUID.randomUUID().toString()).errorCode()).isEqualTo("PAYMENT_WRONG_STATUS");
        assertThat(post(ADMIN, ORDERS + "/99999999/refuse", "{'reason': 'ticket 78'}").errorCode()).isEqualTo("PAYMENT_ORDER_NOT_FOUND");
        assertThat(post(account, ORDERS + "/" + id + "/refuse", "{'reason': 'for me'}").errorCode()).isEqualTo("FORBIDDEN");
        assertThat(wallet(account)).isEqualTo("[0, 0]");
        assertThat(get(ADMIN, "/admin/player/audit?targetType=ORDER&targetId=" + id).getBody().get("items")).hasSize(1);
    }

    /** Paid 0.99 instead of 1.99. */
    private long inReview(long account) throws Exception {
        long id = newOrder(account, 1);
        assertThat(callbackPaid(id, 99).text("outcome")).isEqualTo("WRONG_AMOUNT");
        return id;
    }

    private Answer accept(long id, String key) throws Exception {
        return post(ADMIN, ORDERS + "/" + id + "/accept", key, "{'reason': 'ticket 77: the bank took a fee'}");
    }

    private Answer callbackPaid(long id, long amountMinor) throws Exception {
        return paymentCallback(paymentMessage(id, "tx-admin-" + id, "PAID", amountMinor));
    }
}
