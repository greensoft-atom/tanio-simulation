package io.tanio.player.payment.domain;

import io.tanio.player.wallet.domain.Currency;
import java.time.Duration;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * One order of a gem pack. Gems and price are copied from the product, so a later change of the product doesn't touch it.
 * Every change of the status has its own method, and each one refuses a status from which it isn't allowed.
 */
@Entity
@Table(name = "payment_order")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentOrder {

    private static final int NOTE_LENGTH = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    private Long productId;
    private Long gems;
    @Enumerated(EnumType.STRING)
    private Currency currency;
    private Long amountMinor;
    private String realCurrency;
    @Enumerated(EnumType.STRING)
    private OrderStatus status;
    /** The id of the payment in the payment API. Unique: one payment can never pay two orders. */
    private String paymentTxId;
    /** Why it's in REVIEW, FAILED or REFUSED. */
    private String statusNote;
    private Instant createdAt;
    private Instant expiresAt;
    private Instant paidAt;
    private Instant reversedAt;

    public static PaymentOrder create(Long accountId, PaymentProduct product, Instant now, Duration lifetime) {
        PaymentOrder order = new PaymentOrder();
        order.accountId = accountId;
        order.productId = product.getId();
        order.gems = product.getGems();
        order.currency = product.getCurrency();
        order.amountMinor = product.getAmountMinor();
        order.realCurrency = product.getRealCurrency();
        order.status = OrderStatus.CREATED;
        order.createdAt = now;
        order.expiresAt = now.plus(lifetime);
        return order;
    }

    /** The paid money is exactly the price of the order. */
    public boolean isPriceOf(long paidMinor, String paidCurrency) {
        return amountMinor == paidMinor && realCurrency.equals(paidCurrency);
    }

    /** The caller gives the gems in the same transaction. */
    public void pay(String txId, Instant now) {
        require(status.canBePaid(), "be paid");
        status = OrderStatus.PAID;
        paymentTxId = txId;
        paidAt = now;
    }

    /** Paid, but another amount. The gems wait for an admin. */
    public void review(String txId, String note) {
        require(status.canBePaid(), "go to REVIEW");
        status = OrderStatus.REVIEW;
        paymentTxId = txId;
        statusNote = shorten(note);
    }

    public void fail(String note) {
        require(status == OrderStatus.CREATED, "fail");
        status = OrderStatus.FAILED;
        statusNote = shorten(note);
    }

    public void expire() {
        require(status == OrderStatus.CREATED, "expire");
        status = OrderStatus.EXPIRED;
    }

    /** The money went back. The caller takes the gems back in the same transaction. */
    public void reverse(Instant now) {
        require(status == OrderStatus.PAID, "be reversed");
        status = OrderStatus.REVERSED;
        reversedAt = now;
    }

    /** An admin accepts the other amount. The caller gives the gems in the same transaction. */
    public void accept(Instant now) {
        require(status == OrderStatus.REVIEW, "be accepted");
        status = OrderStatus.PAID;
        paidAt = now;
    }

    public void refuse(String note) {
        require(status == OrderStatus.REVIEW, "be refused");
        status = OrderStatus.REFUSED;
        statusNote = shorten(note);
    }

    /** The money went back before any gems were given: closed without gems, and a later "paid" of this payment changes nothing. */
    public void closeByRefund(String txId, String note) {
        require(status.canBePaid() || status == OrderStatus.REVIEW, "be closed by a refund");
        status = OrderStatus.REFUSED;
        paymentTxId = txId;
        statusNote = shorten(note);
    }

    public boolean isOver(Instant now) {
        return !now.isBefore(expiresAt);
    }

    private void require(boolean allowed, String change) {
        if (!allowed) {
            throw new IllegalStateException("Order " + id + " is " + status + " and can't " + change);
        }
    }

    private static String shorten(String note) {
        return note.length() <= NOTE_LENGTH ? note : note.substring(0, NOTE_LENGTH);
    }
}
