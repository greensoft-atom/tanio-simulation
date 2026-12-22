package io.tanio.player.payment.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.player.payment.domain.PaymentEvent;
import io.tanio.player.payment.domain.PaymentOutcome;
import java.time.Instant;
import java.util.List;
import lombok.Value;

/** An order and every message of the payment API about it, for admins. */
@Value
public class OrderDetails {
    OrderInfo order;
    List<Message> messages;

    @Value
    public static class Message {
        Long id;
        PaymentEvent.Source source;
        PaymentOutcome outcome;
        /** As it arrived. */
        JsonNode payload;
        Instant createdAt;
    }
}
