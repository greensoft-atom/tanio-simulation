package io.tanio.player.payment.application;

import io.tanio.player.payment.domain.OrderStatus;
import io.tanio.player.payment.domain.PaymentOrder;
import io.tanio.player.wallet.domain.Currency;
import java.time.Instant;
import lombok.Value;

/** One order, read-only. The same object for the player and for admins. */
@Value
public class OrderInfo {
    Long id;
    Long accountId;
    Long productId;
    long gems;
    Currency currency;
    long amountMinor;
    String realCurrency;
    OrderStatus status;
    String paymentTxId;
    String statusNote;
    Instant createdAt;
    Instant expiresAt;
    Instant paidAt;
    Instant reversedAt;

    static OrderInfo of(PaymentOrder o) {
        return new OrderInfo(o.getId(), o.getAccountId(), o.getProductId(), o.getGems(), o.getCurrency(), o.getAmountMinor(),
                o.getRealCurrency(), o.getStatus(), o.getPaymentTxId(), o.getStatusNote(), o.getCreatedAt(), o.getExpiresAt(),
                o.getPaidAt(), o.getReversedAt());
    }
}
