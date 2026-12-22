package io.tanio.player.payment.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentProductRepository extends JpaRepository<PaymentProduct, Long> {

    List<PaymentProduct> findByEnabledTrueOrderBySortAscIdAsc();
}
