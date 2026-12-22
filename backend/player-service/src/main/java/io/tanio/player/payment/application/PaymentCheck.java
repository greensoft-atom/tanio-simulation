package io.tanio.player.payment.application;

import io.tanio.common.data.NightlyCheck;
import io.tanio.player.payment.domain.OrderStatus;
import io.tanio.player.payment.domain.PaymentEventRepository;
import io.tanio.player.payment.domain.PaymentOrderRepository;
import io.tanio.player.payment.domain.PaymentOutcome;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Payments that a person must look at (docs/backend/database.md, section 11). */
@Component
@RequiredArgsConstructor
class PaymentCheck implements NightlyCheck {

    private final PaymentOrderRepository orders;
    private final PaymentEventRepository events;
    private final Clock clock;

    @Override
    public String name() {
        return "payments";
    }

    @Override
    public List<String> problems() {
        Instant now = clock.instant();
        List<String> problems = new ArrayList<>();
        long review = orders.countByStatusAndCreatedAtBefore(OrderStatus.REVIEW, now);
        if (review > 0) {
            problems.add(review + " orders wait for an admin: GET /payments/orders?status=REVIEW");
        }
        long stuck = orders.countByStatusAndCreatedAtBefore(OrderStatus.CREATED, now.minus(Duration.ofHours(1)));
        if (stuck > 0) {
            problems.add(stuck + " orders are open for more than an hour. Does the job payment-verify run?");
        }
        List<PaymentOutcome> needAdmin = Arrays.stream(PaymentOutcome.values()).filter(PaymentOutcome::needsAdmin).collect(Collectors.toList());
        events.findByOutcomeInAndCreatedAtAfterOrderByIdAsc(needAdmin, now.minus(Duration.ofHours(25))).forEach(e -> problems.add(
                "message " + e.getId() + " of the payment API: " + e.getOutcome() + ", order " + e.getOrderId()));
        return problems;
    }
}
