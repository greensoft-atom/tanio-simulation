package io.tanio.player.payment.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentEventRepository extends JpaRepository<PaymentEvent, Long> {

    List<PaymentEvent> findByOrderIdOrderByIdAsc(Long orderId);

    List<PaymentEvent> findByOutcomeInAndCreatedAtAfterOrderByIdAsc(Collection<PaymentOutcome> outcomes, Instant after);
}
