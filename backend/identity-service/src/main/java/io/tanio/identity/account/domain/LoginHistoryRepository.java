package io.tanio.identity.account.domain;

import java.time.Instant;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoginHistoryRepository extends JpaRepository<LoginHistory, Long> {

    long countByIpAndCreatedAtAfterAndResultIn(String ip, Instant after, Collection<LoginResult> results);
}
