package io.tanio.player.admin.application;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.data.Transactions;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.player.payment.application.OrderDetails;
import io.tanio.player.payment.application.OrderInfo;
import io.tanio.player.payment.application.PaymentService;
import io.tanio.player.payment.domain.OrderStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * What an admin can do with orders for real money. Only an order in REVIEW needs a decision: the payment API reported
 * another amount than the price. Everything else is booked by the payment module alone.
 */
@Service
@RequiredArgsConstructor
public class AdminPaymentService {

    private static final String ORDER = "ORDER";

    private final PaymentService payments;
    private final AdminAudit audit;
    private final Transactions transactions;

    public PageResponse<OrderInfo> orders(Long accountId, OrderStatus status, PageQuery page) {
        return payments.find(accountId, status, page);
    }

    public OrderDetails order(Long orderId) {
        return payments.details(orderId);
    }

    /** The player gets the gems of the order. It runs inside requests.once(…), so a double click gives them once. */
    @Transactional(propagation = Propagation.MANDATORY)
    public OrderDetails accept(AdminCall by, Long orderId) {
        OrderInfo order = payments.accept(orderId);
        audit.write(by, "PAYMENT_ACCEPT", ORDER, orderId, "account", order.getAccountId(), "gems", order.getGems(),
                "currency", order.getCurrency(), "note", order.getStatusNote());
        return payments.details(orderId);
    }

    /** The order is closed without gems. The money must go back in the payment system. */
    public OrderDetails refuse(AdminCall by, Long orderId) {
        transactions.run(() -> {
            OrderInfo order = payments.refuse(orderId, by.getReason());
            return audit.write(by, "PAYMENT_REFUSE", ORDER, orderId, "account", order.getAccountId(), "note", order.getStatusNote());
        });
        return payments.details(orderId);
    }
}
