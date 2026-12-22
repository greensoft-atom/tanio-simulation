package io.tanio.player.payment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tanio.player.wallet.domain.Currency;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import org.junit.jupiter.api.Test;

class PaymentOrderTest {

    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

    @Test
    void copiesTheProduct() {
        PaymentOrder order = newOrder();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CREATED);
        assertThat(order.getGems()).isEqualTo(1200);
        assertThat(order.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(30)));
        assertThat(order.isPriceOf(199, "USD")).isTrue();
        assertThat(order.isPriceOf(199, "EUR")).isFalse();
        assertThat(order.isPriceOf(99, "USD")).isFalse();
        assertThat(order.isOver(NOW.plus(Duration.ofMinutes(29)))).isFalse();
        assertThat(order.isOver(NOW.plus(Duration.ofMinutes(30)))).isTrue();
    }

    @Test
    void aLatePaymentCounts() {
        PaymentOrder order = newOrder();
        order.expire();
        order.pay("tx-1", NOW);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(order.getPaymentTxId()).isEqualTo("tx-1");
        order.reverse(NOW);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.REVERSED);
    }

    @Test
    void onlyAllowedChanges() {
        PaymentOrder paid = newOrder();
        paid.pay("tx-1", NOW);
        assertThatThrownBy(() -> paid.pay("tx-2", NOW)).hasMessage("Order null is PAID and can't be paid");
        assertThatThrownBy(paid::expire).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> paid.fail("no")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> paid.accept(NOW)).isInstanceOf(IllegalStateException.class);

        PaymentOrder review = newOrder();
        review.review("tx-3", "Paid 99 USD");
        assertThatThrownBy(() -> review.reverse(NOW)).as("no gems were given").isInstanceOf(IllegalStateException.class);
        review.refuse(String.join("", Collections.nCopies(300, "x")));
        assertThat(review.getStatusNote()).as("the column has 255 characters").hasSize(255);
    }

    private static PaymentOrder newOrder() {
        PaymentProduct product = new PaymentProduct(1L, "BLUE_1200", 1200L, Currency.BLUE, 199L, "USD", 1, true);
        return PaymentOrder.create(5L, product, NOW, Duration.ofMinutes(30));
    }
}
