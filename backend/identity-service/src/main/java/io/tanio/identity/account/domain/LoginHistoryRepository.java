package io.tanio.identity.account.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoginHistoryRepository extends JpaRepository<LoginHistory, Long> {

    List<LoginHistory> findTop20ByAccountIdOrderByCreatedAtDesc(Long accountId);

    long countByIpAndCreatedAtAfterAndResultIn(String ip, Instant after, Collection<LoginResult> results);

    /** Newest first. The id grows with the time, so it's the cursor. */
    @Query("select l from LoginHistory l where l.accountId = :accountId and l.id < :beforeId order by l.id desc")
    List<LoginHistory> findPage(@Param("accountId") Long accountId, @Param("beforeId") Long beforeId, Pageable limit);

    @Modifying
    @Query("delete from LoginHistory l where l.accountId = :accountId")
    int deleteAllOf(@Param("accountId") Long accountId);
}
