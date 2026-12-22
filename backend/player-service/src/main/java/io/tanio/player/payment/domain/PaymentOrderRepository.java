package io.tanio.player.payment.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentOrderRepository extends JpaRepository<PaymentOrder, Long> {

    /** Without loading the order: it's loaded after the player is locked, so it can't be old. */
    @Query("select o.accountId from PaymentOrder o where o.id = :id")
    Optional<Long> accountIdOf(@Param("id") Long id);

    long countByAccountIdAndStatus(Long accountId, OrderStatus status);

    boolean existsByPaymentTxId(String paymentTxId);

    /** Oldest first, so none waits for ever. */
    @Query("select o.id from PaymentOrder o where o.status = :status and o.createdAt < :before order by o.createdAt")
    List<Long> idsOf(@Param("status") OrderStatus status, @Param("before") Instant before, Pageable limit);

    long countByStatusAndCreatedAtBefore(OrderStatus status, Instant before);

    /** Newest first. Every filter may be null. */
    @Query("select o from PaymentOrder o where (:accountId is null or o.accountId = :accountId)"
            + " and (:status is null or o.status = :status) and o.id < :beforeId order by o.id desc")
    List<PaymentOrder> find(@Param("accountId") Long accountId, @Param("status") OrderStatus status,
            @Param("beforeId") Long beforeId, Pageable limit);
}
