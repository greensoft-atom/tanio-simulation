package io.tanio.player.payment.application;

import java.time.Instant;
import lombok.Value;

/**
 * What the payment API says about an order: in a callback, or as the answer when we ask. The format of the callback is
 * our own contract (docs/backend/economy-and-shop.md, section 3), so the real API is translated into it in the layer infra.
 */
@Value
public class PaymentResult {

    public enum Status {
        PAID, FAILED, REFUNDED,
        /** Nothing happened yet. Only an answer when we ask, never a callback. */
        PENDING
    }

    Long orderId;
    /** The id of the payment in the payment API. Needed for PAID and REFUNDED. */
    String paymentTxId;
    Status status;
    /** What was really paid, in the smallest unit: 199 = 1.99 USD. Needed for PAID. */
    Long amountMinor;
    String realCurrency;
    Instant occurredAt;

    public static PaymentResult pending(Long orderId) {
        return new PaymentResult(orderId, null, Status.PENDING, null, null, null);
    }

    /** @return what is missing, or null if it can be booked */
    public String problem() {
        if (orderId == null || status == null) {
            return "orderId and status are needed";
        }
        if ((status == Status.PAID || status == Status.REFUNDED) && (paymentTxId == null || paymentTxId.isEmpty())) {
            return "paymentTxId is needed for " + status;
        }
        if (status == Status.PAID && (amountMinor == null || realCurrency == null)) {
            return "amountMinor and realCurrency are needed for PAID";
        }
        return null;
    }
}
