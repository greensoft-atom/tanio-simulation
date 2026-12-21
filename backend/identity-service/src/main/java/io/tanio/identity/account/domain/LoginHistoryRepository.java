package io.tanio.identity.account.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoginHistoryRepository extends JpaRepository<LoginHistory, Long> {

    List<LoginHistory> findTop20ByAccountIdOrderByCreatedAtDesc(Long accountId);

    long countByIpAndCreatedAtAfterAndResultIn(String ip, Instant after, Collection<LoginResult> results);
}
