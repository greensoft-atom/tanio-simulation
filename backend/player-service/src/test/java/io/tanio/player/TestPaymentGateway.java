package io.tanio.player;

import io.tanio.player.payment.application.OrderInfo;
import io.tanio.player.payment.application.PaymentApiException;
import io.tanio.player.payment.application.PaymentGateway;
import io.tanio.player.payment.application.PaymentResult;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Primary;

/** The payment API in the tests. Like the stub it pays every order, unless a test wants another answer. */
@Primary
class TestPaymentGateway implements PaymentGateway {

    private final Map<Long, PaymentResult.Status> answers = new ConcurrentHashMap<>();
    private final Clock clock;
    private volatile boolean down;

    TestPaymentGateway(Clock clock) {
        this.clock = clock;
    }

    /** From now on the API says this about the order. */
    void answer(long orderId, PaymentResult.Status status) {
        answers.put(orderId, status);
    }

    /** The API doesn't answer at all. Switch it on again in a finally block. */
    void down(boolean isDown) {
        down = isDown;
    }

    static String txId(long orderId) {
        return "TEST-" + orderId;
    }

    @Override
    public String start(OrderInfo order) {
        checkUp();
        return "test:order/" + order.getId();
    }

    @Override
    public PaymentResult verify(OrderInfo order) {
        checkUp();
        PaymentResult.Status status = answers.getOrDefault(order.getId(), PaymentResult.Status.PAID);
        return status == PaymentResult.Status.PENDING ? PaymentResult.pending(order.getId())
                : new PaymentResult(order.getId(), txId(order.getId()), status, order.getAmountMinor(), order.getRealCurrency(), clock.instant());
    }

    private void checkUp() {
        if (down) {
            throw new PaymentApiException("test: the payment API is down");
        }
    }
}
