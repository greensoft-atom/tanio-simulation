package io.tanio.player.shop.domain;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryTxRepository extends JpaRepository<InventoryTx, Long> {

    boolean existsByAccountIdAndReasonAndRefIdAndItemDefId(Long accountId, InventoryReason reason, String refId, Long itemDefId);

    /** Newest first. */
    @Query("select t from InventoryTx t where t.accountId = :accountId and t.reason = :reason and t.id < :beforeId order by t.id desc")
    List<InventoryTx> history(@Param("accountId") Long accountId, @Param("reason") InventoryReason reason, @Param("beforeId") Long beforeId,
            Pageable limit);

    /** Players with at least `atLeast` missing items since then, the most first. */
    @Query("select t.accountId as accountId, sum(t.missing) as missing from InventoryTx t where t.reason = :reason and t.createdAt >= :since"
            + " and t.missing > 0 group by t.accountId having sum(t.missing) >= :atLeast order by sum(t.missing) desc")
    List<MissingSum> missingSince(@Param("reason") InventoryReason reason, @Param("since") Instant since, @Param("atLeast") long atLeast,
            Pageable limit);

    interface MissingSum {
        Long getAccountId();

        Long getMissing();
    }
}
