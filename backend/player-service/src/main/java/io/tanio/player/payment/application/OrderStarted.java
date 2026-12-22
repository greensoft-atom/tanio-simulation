package io.tanio.player.payment.application;

import lombok.Value;

/** A new order. The client opens the payment page, and calls confirm when the player comes back. */
@Value
public class OrderStarted {
    OrderInfo order;
    String paymentUrl;
}
