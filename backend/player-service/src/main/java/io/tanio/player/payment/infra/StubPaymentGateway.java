package io.tanio.player.payment.infra;

import io.tanio.player.payment.application.OrderInfo;
import io.tanio.player.payment.application.PaymentGateway;
import io.tanio.player.payment.application.PaymentResult;
import java.time.Clock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Test payments for developers: every order is paid at once, without money. In production it would give gems away, so the
 * service doesn't start with it there.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "tanio.payment.gateway", havingValue = "stub")
class StubPaymentGateway implements PaymentGateway {

    private final Clock clock;

    StubPaymentGateway(@Value("${tanio.environment}") String environment, Clock clock) {
        if (!environment.equals("dev")) {
            throw new IllegalStateException("tanio.payment.gateway=stub gives gems without money. It works only with tanio.environment=dev");
        }
        this.clock = clock;
        log.warn("Test payments: every order is paid at once, without money (tanio.payment.gateway=stub)");
    }

    /** There's no page. The client calls confirm at once, and the order is paid. */
    @Override
    public String start(OrderInfo order) {
        return "stub:order/" + order.getId();
    }

    @Override
    public PaymentResult verify(OrderInfo order) {
        return new PaymentResult(order.getId(), "STUB-" + order.getId(), PaymentResult.Status.PAID, order.getAmountMinor(),
                order.getRealCurrency(), clock.instant());
    }
}
