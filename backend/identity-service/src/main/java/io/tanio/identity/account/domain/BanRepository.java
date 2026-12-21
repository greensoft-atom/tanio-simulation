package io.tanio.identity.account.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BanRepository extends JpaRepository<Ban, Long> {

    List<Ban> findByAccountIdOrderByIdDesc(Long accountId);

    /** The active ban. There's at most one, because only an active account can be banned. */
    Optional<Ban> findFirstByAccountIdAndLiftedAtIsNullOrderByIdDesc(Long accountId);

    @Query("select b.accountId from Ban b where b.expiresAt <= :now and b.liftedAt is null order by b.accountId")
    List<Long> findAccountsWithExpiredBan(@Param("now") Instant now);
}
