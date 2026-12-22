package io.tanio.player.payment.infra;

import io.tanio.player.payment.application.OrderInfo;
import io.tanio.player.payment.application.PaymentApiException;
import io.tanio.player.payment.application.PaymentGateway;
import io.tanio.player.payment.application.PaymentResult;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** No payment API is connected (tanio.payment.gateway=none): nobody can buy gems. Callbacks still work. */
@Component
@ConditionalOnProperty(name = "tanio.payment.gateway", havingValue = "none", matchIfMissing = true)
class NoPaymentGateway implements PaymentGateway {

    @Override
    public String start(OrderInfo order) {
        throw new PaymentApiException("no payment API is connected (tanio.payment.gateway=none)");
    }

    @Override
    public PaymentResult verify(OrderInfo order) {
        throw new PaymentApiException("no payment API is connected (tanio.payment.gateway=none)");
    }
}
