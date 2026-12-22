package io.tanio.identity.account.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import javax.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuthSessionRepository extends JpaRepository<AuthSession, Long> {

    /** SELECT ... FOR UPDATE: two refreshes of the same device run one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AuthSession s where s.id = :id")
    Optional<AuthSession> lockById(@Param("id") Long id);

    @Query("select s from AuthSession s where s.accountId = :accountId and s.revokedAt is null and s.expiresAt > :now order by s.id desc")
    List<AuthSession> findActive(@Param("accountId") Long accountId, @Param("now") Instant now);

    @Modifying
    @Query("delete from AuthSession s where s.accountId = :accountId")
    int deleteAllOf(@Param("accountId") Long accountId);

    /** @return how many sessions were still active */
    @Modifying
    @Query("update AuthSession s set s.revokedAt = :now, s.revokeReason = :reason"
            + " where s.accountId = :accountId and s.id <> :exceptId and s.revokedAt is null and s.expiresAt > :now")
    int revokeAll(@Param("accountId") Long accountId, @Param("exceptId") Long exceptId,
            @Param("reason") RevokeReason reason, @Param("now") Instant now);
}
