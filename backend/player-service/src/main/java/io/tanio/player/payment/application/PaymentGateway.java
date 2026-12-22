package io.tanio.player.payment.application;

/**
 * The connection to the payment API. The implementations are in the layer infra: today a stub for tests, later the real
 * one. Both methods are called outside a transaction, because they may wait for the network.
 */
public interface PaymentGateway {

    /**
     * Tells the payment API about a new order.
     *
     * @return the address of the payment page, which the client opens
     * @throws PaymentApiException no answer, or the API refused
     */
    String start(OrderInfo order);

    /**
     * Asks the payment API what happened with an order.
     *
     * @return PENDING if nothing happened yet
     * @throws PaymentApiException no answer
     */
    PaymentResult verify(OrderInfo order);
}
