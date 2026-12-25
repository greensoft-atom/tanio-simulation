package io.tanio.player.payment.application;

import io.tanio.common.error.ApiException;
import io.tanio.player.payment.domain.OrderStatus;
import io.tanio.player.payment.domain.PaymentEvent;
import io.tanio.player.payment.domain.PaymentEventRepository;
import io.tanio.player.payment.domain.PaymentOrder;
import io.tanio.player.payment.domain.PaymentOrderRepository;
import io.tanio.player.payment.domain.PaymentOutcome;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.wallet.application.WalletService;
import io.tanio.player.wallet.domain.WalletReason;
import java.time.Clock;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only class that changes the status of an order, and so the only one that gives or takes gems for real money.
 * Callback, confirm, job and admin can come at the same moment: every method locks the player first, then reads the
 * order, so they run one after the other and the second one sees what the first one did.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class PaymentRecorder {

    private final PaymentOrderRepository orders;
    private final PaymentEventRepository events;
    private final ProfileService profiles;
    private final WalletService wallets;
    private final Clock clock;

    /**
     * Books a message of the payment API and stores it as proof.
     *
     * @param result  checked, not PENDING
     * @param payload the message as it arrived, JSON
     */
    @Transactional(propagation = Propagation.MANDATORY)
    PaymentOutcome record(PaymentResult result, PaymentEvent.Source source, String payload) {
        Optional<Locked> locked = lock(result.getOrderId());
        PaymentOutcome outcome = locked.map(it -> apply(it, result)).orElse(PaymentOutcome.UNKNOWN_ORDER);
        if (outcome.needsAdmin()) {
            log.error("Payment {} for order {} can't be booked: {}. An admin must look at it", result.getPaymentTxId(),
                    result.getOrderId(), outcome);
        }
        events.save(PaymentEvent.of(locked.isPresent() ? result.getOrderId() : null, source, payload, outcome, clock.instant()));
        return outcome;
    }

    /** @return true if the order was open and its time is over now */
    @Transactional(propagation = Propagation.MANDATORY)
    boolean expire(Long orderId) {
        PaymentOrder order = lock(orderId).orElseThrow(IllegalStateException::new).order;
        if (order.getStatus() != OrderStatus.CREATED || !order.isOver(clock.instant())) {
            return false;
        }
        order.expire();
        return true;
    }

    /** An admin gives the gems of an order in REVIEW, although another amount was paid. */
    @Transactional(propagation = Propagation.MANDATORY)
    OrderInfo accept(Long orderId) {
        Locked locked = lockForAdmin(orderId);
        locked.order.accept(clock.instant());
        giveGems(locked);
        return OrderInfo.of(locked.order);
    }

    /** An admin closes an order in REVIEW without gems. The money goes back in the payment system. */
    @Transactional(propagation = Propagation.MANDATORY)
    OrderInfo refuse(Long orderId, String reason) {
        Locked locked = lockForAdmin(orderId);
        locked.order.refuse("Refused by an admin: " + reason);
        return OrderInfo.of(locked.order);
    }

    // ---------------------------------------------------------------- messages of the payment API

    private PaymentOutcome apply(Locked locked, PaymentResult result) {
        switch (result.getStatus()) {
            case PAID:
                return paid(locked, result);
            case FAILED:
                return failed(locked.order);
            case REFUNDED:
                return refunded(locked, result);
            default:
                throw new IllegalArgumentException("A PENDING answer changes nothing and isn't recorded");
        }
    }

    private PaymentOutcome paid(Locked locked, PaymentResult result) {
        PaymentOrder order = locked.order;
        String txId = result.getPaymentTxId();
        if (!order.getStatus().canBePaid()) {
            return txId.equals(order.getPaymentTxId()) ? PaymentOutcome.ALREADY_DONE : PaymentOutcome.PAID_TWICE;
        }
        if (orders.existsByPaymentTxId(txId)) {
            return PaymentOutcome.TX_ID_USED;
        }
        if (!order.isPriceOf(result.getAmountMinor(), result.getRealCurrency())) {
            order.review(txId, "Paid " + result.getAmountMinor() + " " + result.getRealCurrency() + ", the price is "
                    + order.getAmountMinor() + " " + order.getRealCurrency());
            return PaymentOutcome.WRONG_AMOUNT;
        }
        order.pay(txId, clock.instant());
        giveGems(locked);
        return PaymentOutcome.CREDITED;
    }

    private static PaymentOutcome failed(PaymentOrder order) {
        if (order.getStatus() != OrderStatus.CREATED) {
            return PaymentOutcome.IGNORED;
        }
        order.fail("The payment API says: failed");
        return PaymentOutcome.FAILED;
    }

    /**
     * Only the payment that paid the order takes the gems back. If it was paid twice, the second payment may go back alone.
     * A refund that comes before any gems (the order is open, or in REVIEW) closes the order for good, so a late "paid"
     * of this payment or an admin's accept can't give gems for money that went back.
     */
    private PaymentOutcome refunded(Locked locked, PaymentResult result) {
        PaymentOrder order = locked.order;
        String txId = result.getPaymentTxId();
        OrderStatus status = order.getStatus();
        if (status.canBePaid() || status == OrderStatus.REVIEW && txId.equals(order.getPaymentTxId())) {
            if (status.canBePaid() && orders.existsByPaymentTxId(txId)) {
                return PaymentOutcome.TX_ID_USED;
            }
            order.closeByRefund(txId, "The payment API says: refunded before any gems were given");
            return PaymentOutcome.CLOSED_BY_REFUND;
        }
        if (!txId.equals(order.getPaymentTxId())) {
            return PaymentOutcome.IGNORED;
        }
        if (status == OrderStatus.REVERSED || status == OrderStatus.REFUSED) {
            return PaymentOutcome.ALREADY_DONE; // REFUSED: no gems were given, the money goes back
        }
        order.reverse(clock.instant());
        wallets.takeBack(locked.player, order.getCurrency(), order.getGems(), WalletReason.PAYMENT_REVERSAL, order.getId().toString());
        return PaymentOutcome.REVERSED;
    }

    // ---------------------------------------------------------------- helpers

    private void giveGems(Locked locked) {
        PaymentOrder order = locked.order;
        wallets.change(locked.player, order.getCurrency(), order.getGems(), WalletReason.PAYMENT, order.getId().toString());
    }

    private Locked lockForAdmin(Long orderId) {
        Locked locked = lock(orderId).orElseThrow(PaymentService::orderNotFound);
        if (locked.order.getStatus() != OrderStatus.REVIEW) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_WRONG_STATUS", "Only an order in REVIEW can be decided. This one is "
                    + locked.order.getStatus());
        }
        return locked;
    }

    /** The player first, then the order: the same order of locks as everywhere (docs/backend/database.md, section 5). */
    private Optional<Locked> lock(Long orderId) {
        return orders.accountIdOf(orderId).map(accountId -> {
            Player player = profiles.lock(accountId);
            return new Locked(player, orders.findById(orderId).orElseThrow(IllegalStateException::new));
        });
    }

    @RequiredArgsConstructor
    private static class Locked {
        final Player player;
        final PaymentOrder order;
    }
}
