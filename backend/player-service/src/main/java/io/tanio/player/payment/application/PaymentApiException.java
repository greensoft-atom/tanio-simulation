package io.tanio.player.payment.application;

/** The payment API didn't answer, or refused. Nothing is booked then; the order is asked again later. */
public class PaymentApiException extends RuntimeException {

    public PaymentApiException(String message) {
        super(message);
    }

    public PaymentApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
