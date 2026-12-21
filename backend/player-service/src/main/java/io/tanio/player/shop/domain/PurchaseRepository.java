package io.tanio.player.shop.domain;

import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PurchaseRepository extends JpaRepository<Purchase, Long> {

    long countByAccountIdAndOfferId(Long accountId, Long offerId);

    /** The offer id of every purchase of these offers: an id is there as often as it was bought. */
    @Query("select p.offerId from Purchase p where p.accountId = :accountId and p.offerId in :offerIds")
    List<Long> offerIds(@Param("accountId") Long accountId, @Param("offerIds") Collection<Long> offerIds);

    /** Newest first. */
    @Query("select p from Purchase p where p.accountId = :accountId and p.id < :beforeId order by p.id desc")
    List<Purchase> history(@Param("accountId") Long accountId, @Param("beforeId") Long beforeId, Pageable limit);
}
