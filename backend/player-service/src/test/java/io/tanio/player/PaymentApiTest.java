package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.Sha256;
import io.tanio.player.payment.application.PaymentResult;
import io.tanio.player.payment.application.PaymentService;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Gem packs for real money: order, payment page, callback, confirm, the job, refunds. */
class PaymentApiTest extends ApiTest {

    @Autowired
    private TestPaymentGateway paymentApi;
    @Autowired
    private PaymentService payments;

    @Test
    void theGemPacks() throws Exception {
        long account = newPlayer(1, 0, 0);
        JsonNode packs = get(account, "/payments/products").getBody();
        assertThat(packs.get("available").asBoolean()).isTrue();
        assertThat(packs.get("products").findValuesAsText("code"))
                .containsExactly("BLUE_1200", "BLUE_3000", "BLUE_8000", "RED_100", "RED_300", "RED_1000");
        assertThat(packs.at("/products/0").toString())
                .isEqualTo("{\"id\":1,\"code\":\"BLUE_1200\",\"gems\":1200,\"currency\":\"BLUE\",\"amountMinor\":199,\"realCurrency\":\"USD\"}");

        db.update("UPDATE payment_product SET enabled = FALSE WHERE code = 'RED_1000'");
        try {
            assertThat(get(account, "/payments/products").getBody().get("products")).hasSize(5);
            assertThat(order(account, 6).errorCode()).isEqualTo("PAYMENT_PRODUCT_NOT_FOUND");
        } finally {
            db.update("UPDATE payment_product SET enabled = TRUE WHERE code = 'RED_1000'");
        }
    }

    @Test
    void anAdminCanStopNewOrders() throws Exception {
        long account = newPlayer(1, 0, 0);
        long open = newOrder(account, 1);
        setting("payment.enabled", 0);
        try {
            assertThat(get(account, "/payments/products").getBody().get("available").asBoolean()).isFalse();
            assertThat(order(account, 1).errorCode()).isEqualTo("PAYMENT_OFF");
            assertThat(confirm(account, open).text("order.status")).as("what is paid is still booked").isEqualTo("PAID");
        } finally {
            setting("payment.enabled", 1);
        }
    }

    @Test
    void buyAPack() throws Exception {
        long account = newPlayer(1, 0, 0);
        Answer started = order(account, 1);
        long id = started.at("order.id").asLong();
        assertThat(started.text("paymentUrl")).isEqualTo("test:order/" + id);
        assertThat(started.text("order.status")).isEqualTo("CREATED");
        assertThat(started.text("order.gems") + " " + started.text("order.amountMinor") + " " + started.text("order.realCurrency"))
                .isEqualTo("1200 199 USD");
        assertThat(Duration.between(instant(started, "order.createdAt"), instant(started, "order.expiresAt"))).isEqualTo(Duration.ofMinutes(30));
        assertThat(wallet(account)).as("nothing before the payment").isEqualTo("[0, 0]");

        Answer confirmed = confirm(account, id);
        assertThat(confirmed.text("order.status")).isEqualTo("PAID");
        assertThat(confirmed.text("order.paymentTxId")).isEqualTo(TestPaymentGateway.txId(id));
        assertThat(confirmed.getBody().get("wallet").toString()).isEqualTo("{\"blue\":1200,\"red\":0}");
        assertThat(confirm(account, id).getBody()).as("again: nothing new").isEqualTo(confirmed.getBody());
        assertThat(wallet(account)).isEqualTo("[1200, 0]");
        JsonNode history = get(account, "/me/wallet/history").getBody().at("/items/0");
        assertThat(history.get("reason").asText() + " " + history.get("refId").asText()).isEqualTo("PAYMENT " + id);
        assertThat(player("vip_points", account)).as("only spent gems count").isZero();
        assertThat(messages(id)).containsExactly("CONFIRM CREDITED");
    }

    @Test
    void wrongOrders() throws Exception {
        long account = newPlayer(1, 0, 0);
        assertThat(order(account, 99).errorCode()).isEqualTo("PAYMENT_PRODUCT_NOT_FOUND");
        assertThat(post(account, "/payments/orders", "{}").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(order(888, 1).errorCode()).isEqualTo("PLAYER_NOT_FOUND");
        long first = newOrder(account, 1);
        for (int i = 0; i < 4; i++) {
            newOrder(account, 2);
        }
        assertThat(order(account, 3).errorCode()).as("5 are open").isEqualTo("PAYMENT_TOO_MANY_ORDERS");
        long other = newPlayer(1, 0, 0);
        assertThat(confirm(other, first).errorCode()).as("not the own order").isEqualTo("PAYMENT_ORDER_NOT_FOUND");
        assertThat(status(first)).isEqualTo("CREATED");
        assertThat(confirm(account, 99_999_999).errorCode()).isEqualTo("PAYMENT_ORDER_NOT_FOUND");
        db.update("UPDATE player SET status = 'BANNED' WHERE account_id = ?", other);
        assertThat(order(other, 1).errorCode()).isEqualTo("AUTH_BANNED");
    }

    @Test
    void thePaymentApiDoesNotAnswer() throws Exception {
        long account = newPlayer(1, 0, 0);
        long id = newOrder(account, 1);
        paymentApi.down(true);
        try {
            assertThat(order(account, 1).errorCode()).isEqualTo("PAYMENT_UNAVAILABLE");
            assertThat(confirm(account, id).text("order.status")).as("the player can ask again later").isEqualTo("CREATED");
        } finally {
            paymentApi.down(false);
        }
        assertThat(confirm(account, id).text("order.status")).isEqualTo("PAID");
    }

    @Test
    void aCallbackPays() throws Exception {
        long account = newPlayer(1, 0, 0);
        long id = newOrder(account, 4);
        String message = paid(id, "tx-" + id, 199);
        assertThat(paymentCallback(message).getBody().toString()).isEqualTo("{\"outcome\":\"CREDITED\"}");
        assertThat(paymentCallback(message).text("outcome")).isEqualTo("ALREADY_DONE");
        assertThat(wallet(account)).isEqualTo("[0, 100]");
        assertThat(confirm(account, id).text("order.paymentTxId")).isEqualTo("tx-" + id);
        assertThat(messages(id)).containsExactly("CALLBACK CREDITED", "CALLBACK ALREADY_DONE");
        assertThat(db.queryForObject("SELECT payload->>'$.paymentTxId' FROM payment_event WHERE order_id = ? LIMIT 1", String.class, id))
                .as("stored as it arrived").isEqualTo("tx-" + id);
    }

    @Test
    void wrongCallbacksChangeNothing() throws Exception {
        long account = newPlayer(1, 0, 0);
        long id = newOrder(account, 1);
        paymentApi.answer(id, PaymentResult.Status.PENDING);
        String message = paid(id, "tx-x", 199);
        String now = String.valueOf(clock.instant().getEpochSecond());
        String old = String.valueOf(clock.instant().minus(Duration.ofMinutes(6)).getEpochSecond());
        assertThat(paymentCallback(message, now, Sha256.hmac("wrong-secret", now + "." + message)).errorCode()).isEqualTo("PAYMENT_BAD_SIGNATURE");
        assertThat(paymentCallback(message, old, Sha256.hmac(PAYMENT_SECRET, old + "." + message)).errorCode()).isEqualTo("PAYMENT_BAD_SIGNATURE");
        assertThat(paymentCallback(message.replace("199", "1999"), now, Sha256.hmac(PAYMENT_SECRET, now + "." + message)).errorCode())
                .as("the body was changed").isEqualTo("PAYMENT_BAD_SIGNATURE");
        assertThat(paymentCallback(message, null, null).errorCode()).isEqualTo("PAYMENT_BAD_SIGNATURE");
        assertThat(paymentCallback("not json").errorCode()).isEqualTo("PAYMENT_BAD_MESSAGE");
        assertThat(paymentCallback("{\"orderId\": " + id + ", \"status\": \"PAID\"}").errorCode()).isEqualTo("PAYMENT_BAD_MESSAGE");
        assertThat(paymentCallback("{\"orderId\": " + id + ", \"status\": \"PENDING\"}").errorCode()).isEqualTo("PAYMENT_BAD_MESSAGE");
        assertThat(paymentCallback("{\"orderId\": " + id + ", \"status\": \"LATER\"}").errorCode()).isEqualTo("PAYMENT_BAD_MESSAGE");
        assertThat(messages(id)).isEmpty();
        assertThat(confirm(account, id).text("order.status")).isEqualTo("CREATED");
        assertThat(wallet(account)).isEqualTo("[0, 0]");
    }

    @Test
    void anotherAmountWaitsForAnAdmin() throws Exception {
        long account = newPlayer(1, 0, 0);
        long id = newOrder(account, 1);
        assertThat(paymentCallback(paid(id, "tx-" + id, 99)).text("outcome")).isEqualTo("WRONG_AMOUNT");
        Answer order = confirm(account, id);
        assertThat(order.text("order.status")).isEqualTo("REVIEW");
        assertThat(order.text("order.statusNote")).isEqualTo("Paid 99 USD, the price is 199 USD");
        assertThat(paymentCallback(paid(id, "tx-" + id, 199).replace("USD", "EUR")).text("outcome")).isEqualTo("ALREADY_DONE");
        assertThat(wallet(account)).isEqualTo("[0, 0]");
    }

    @Test
    void aFailedOrderCanStillBePaid() throws Exception {
        long account = newPlayer(1, 0, 0);
        long id = newOrder(account, 1);
        assertThat(paymentCallback(paymentMessage(id, "tx-" + id, "FAILED", 199)).text("outcome")).isEqualTo("FAILED");
        assertThat(paymentCallback(paymentMessage(id, "tx-" + id, "FAILED", 199)).text("outcome")).isEqualTo("IGNORED");
        assertThat(confirm(account, id).text("order.status")).as("the player tried again on the page").isEqualTo("PAID");
    }

    @Test
    void aRefundTakesTheGemsBack() throws Exception {
        long account = newPlayer(5, 0, 0);
        long id = newOrder(account, 1);
        confirm(account, id);
        buy(account, "SHAPE_BLUE", "BLUE", 300);
        String txId = TestPaymentGateway.txId(id);
        assertThat(paymentCallback(paymentMessage(id, "other-payment", "REFUNDED", 199)).text("outcome")).as("not the payment of this order")
                .isEqualTo("IGNORED");
        assertThat(paymentCallback(paymentMessage(id, txId, "REFUNDED", 199)).text("outcome")).isEqualTo("REVERSED");
        assertThat(paymentCallback(paymentMessage(id, txId, "REFUNDED", 199)).text("outcome")).isEqualTo("ALREADY_DONE");
        assertThat(wallet(account)).as("the 300 are spent already").isEqualTo("[-300, 0]");
        assertThat(confirm(account, id).at("order.reversedAt").isTextual()).isTrue();
        assertThat(buy(account, "MINE", "BLUE", 20).errorCode()).isEqualTo("SHOP_INSUFFICIENT_FUNDS");
        assertThat(get(account, "/me/wallet/history").getBody().at("/items/0/reason").asText()).isEqualTo("PAYMENT_REVERSAL");
    }

    @Test
    void aRefundBeforeAnyGemsClosesTheOrderForGood() throws Exception {
        long account = newPlayer(1, 0, 0);
        long open = newOrder(account, 1);
        String early = "tx-early-" + open;
        assertThat(paymentCallback(paymentMessage(open, early, "REFUNDED", 199)).text("outcome")).isEqualTo("CLOSED_BY_REFUND");
        assertThat(paymentCallback(paid(open, early, 199)).text("outcome")).as("a late 'paid' of the same payment")
                .isEqualTo("ALREADY_DONE");
        assertThat(paymentCallback(paymentMessage(open, early, "REFUNDED", 199)).text("outcome")).isEqualTo("ALREADY_DONE");
        Answer closed = confirm(account, open);
        assertThat(closed.text("order.status")).isEqualTo("REFUSED");
        assertThat(closed.text("order.statusNote")).isEqualTo("The payment API says: refunded before any gems were given");

        long review = newOrder(account, 1);
        assertThat(paymentCallback(paid(review, "tx-" + review, 99)).text("outcome")).isEqualTo("WRONG_AMOUNT");
        assertThat(paymentCallback(paymentMessage(review, "tx-" + review, "REFUNDED", 99)).text("outcome")).isEqualTo("CLOSED_BY_REFUND");
        assertThat(confirm(account, review).text("order.status")).as("so an admin can't accept it any more").isEqualTo("REFUSED");
        assertThat(wallet(account)).isEqualTo("[0, 0]");
    }

    @Test
    void anOrderIsPaidOnce() throws Exception {
        clock.goForward(Duration.ofMinutes(3)); // so the job also asks about the orders of the other tests
        for (int round = 0; round < 5; round++) {
            long account = newPlayer(1, 0, 0);
            long id = newOrder(account, 1);
            clock.goForward(Duration.ofMinutes(3));
            String message = paid(id, TestPaymentGateway.txId(id), 199);
            List<Answer> answers = parallel(6, i -> () -> i == 0 ? paymentCallback(message)
                    : i == 1 ? new Answer(200, json.valueToTree(payments.verifyOpenOrders())) : confirm(account, id));
            assertThat(answers).allSatisfy(a -> assertThat(a.getStatus()).isEqualTo(200));
            assertThat(wallet(account)).isEqualTo("[1200, 0]");
            assertThat(messages(id).stream().filter(m -> m.endsWith(" CREDITED"))).hasSize(1);
            assertThat(messages(id)).as("every callback is stored").anyMatch(m -> m.startsWith("CALLBACK "));
        }
    }

    @Test
    void onePaymentCantPayTwoOrders() throws Exception {
        long account = newPlayer(1, 0, 0);
        long first = newOrder(account, 1);
        long second = newOrder(account, 1);
        paymentApi.answer(second, PaymentResult.Status.PENDING);
        paymentCallback(paid(first, "tx-same-" + first, 199));
        assertThat(paymentCallback(paid(second, "tx-same-" + first, 199)).text("outcome")).isEqualTo("TX_ID_USED");
        assertThat(confirm(account, second).text("order.status")).isEqualTo("CREATED");
        assertThat(wallet(account)).isEqualTo("[1200, 0]");
    }

    @Test
    void anOrderPaidTwiceGivesTheGemsOnce() throws Exception {
        long account = newPlayer(1, 0, 0);
        long id = newOrder(account, 1);
        confirm(account, id);
        assertThat(paymentCallback(paid(id, "second-payment", 199)).text("outcome")).isEqualTo("PAID_TWICE");
        assertThat(paymentCallback(paymentMessage(id, "second-payment", "REFUNDED", 199)).text("outcome")).as("the second one went back alone")
                .isEqualTo("IGNORED");
        assertThat(wallet(account)).isEqualTo("[1200, 0]");
    }

    @Test
    void anUnknownOrderIsStoredForAnAdmin() throws Exception {
        assertThat(paymentCallback(paid(77_777_777, "tx-unknown", 199)).text("outcome")).isEqualTo("UNKNOWN_ORDER");
        assertThat(count("payment_event WHERE order_id IS NULL AND payload->>'$.paymentTxId' = 'tx-unknown'")).isEqualTo(1);
    }

    @Test
    void theJobAsksAndCloses() throws Exception {
        long account = newPlayer(1, 0, 0);
        long silent = newOrder(account, 1);
        long paid = newOrder(account, 2);
        paymentApi.answer(silent, PaymentResult.Status.PENDING);
        payments.verifyOpenOrders();
        assertThat(status(paid)).as("too young: the player is still on the payment page").isEqualTo("CREATED");
        clock.goForward(Duration.ofMinutes(3));
        assertThat(payments.verifyOpenOrders()).matches("\\d+ open orders: \\d+ paid, \\d+ expired, 0 without an answer");
        assertThat(status(silent) + " " + status(paid)).isEqualTo("CREATED PAID");
        assertThat(wallet(account)).isEqualTo("[3000, 0]");
        paymentApi.down(true);
        try {
            clock.goForward(Duration.ofMinutes(30));
            assertThat(payments.verifyOpenOrders()).endsWith(" without an answer").doesNotEndWith(" 0 without an answer");
        } finally {
            paymentApi.down(false);
        }
        assertThat(status(silent)).as("the time is over").isEqualTo("EXPIRED");
        assertThat(paymentCallback(paid(silent, "tx-late-" + silent, 199)).text("outcome")).as("a late payment still counts").isEqualTo("CREDITED");
        assertThat(wallet(account)).isEqualTo("[4200, 0]");
    }

    // ---------------------------------------------------------------- helpers

    private Answer order(long account, long productId) throws Exception {
        return post(account, "/payments/orders", "{'productId': " + productId + "}");
    }

    private Answer confirm(long account, long orderId) throws Exception {
        return post(account, "/payments/orders/" + orderId + "/confirm", null);
    }

    private String status(long orderId) {
        return db.queryForObject("SELECT status FROM payment_order WHERE id = ?", String.class, orderId);
    }

    /** "SOURCE OUTCOME" of every stored message, oldest first. */
    private List<String> messages(long orderId) {
        return db.queryForList("SELECT CONCAT(source, ' ', outcome) FROM payment_event WHERE order_id = ? ORDER BY id", String.class, orderId);
    }

    private static String paid(long orderId, String txId, long amountMinor) {
        return paymentMessage(orderId, txId, "PAID", amountMinor);
    }

    private static Instant instant(Answer answer, String field) {
        return Instant.parse(answer.text(field));
    }
}
