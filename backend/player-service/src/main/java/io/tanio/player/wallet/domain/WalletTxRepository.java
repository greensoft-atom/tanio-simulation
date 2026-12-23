package io.tanio.player.wallet.domain;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletTxRepository extends JpaRepository<WalletTx, Long> {

    boolean existsByAccountIdAndReasonAndRefId(Long accountId, WalletReason reason, String refId);

    @Query("select t from WalletTx t where t.accountId = :accountId and t.id < :beforeId order by t.id desc")
    List<WalletTx> history(@Param("accountId") Long accountId, @Param("beforeId") Long beforeId, Pageable limit);
}
