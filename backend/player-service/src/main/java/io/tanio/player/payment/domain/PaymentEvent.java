package io.tanio.player.payment.domain;

import java.time.Instant;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A message of the payment API as it arrived, and what it changed. The proof in a dispute; never changed or deleted. */
@Entity
@Table(name = "payment_event")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentEvent {

    /** How the message came. */
    public enum Source {
        /** The payment API called us, signed. */
        CALLBACK,
        /** We asked, because the player came back to the game. */
        CONFIRM,
        /** We asked, because the order was open for a while. */
        JOB
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** Empty if there's no such order. */
    private Long orderId;
    @Enumerated(EnumType.STRING)
    private Source source;
    @Column(columnDefinition = "json")
    private String payload;
    @Enumerated(EnumType.STRING)
    private PaymentOutcome outcome;
    private Instant createdAt;

    public static PaymentEvent of(Long orderId, Source source, String payload, PaymentOutcome outcome, Instant now) {
        PaymentEvent event = new PaymentEvent();
        event.orderId = orderId;
        event.source = source;
        event.payload = payload;
        event.outcome = outcome;
        event.createdAt = now;
        return event;
    }
}
