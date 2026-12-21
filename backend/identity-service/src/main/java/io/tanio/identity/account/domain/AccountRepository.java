package io.tanio.identity.account.domain;

import io.tanio.common.events.AccountStatus;
import java.util.List;
import java.util.Optional;
import javax.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByUsername(String username);

    boolean existsByUsername(String username);

    /** Newest first. Without a status: all. The username may be only the beginning: "tank%". */
    @Query("select a from Account a where a.username like :username escape '!' and (:status is null or a.status = :status)"
            + " and a.id < :beforeId order by a.id desc")
    List<Account> search(@Param("username") String username, @Param("status") AccountStatus status,
            @Param("beforeId") Long beforeId, Pageable limit);

    /** SELECT ... FOR UPDATE: parallel logins of one account run one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> lockById(@Param("id") Long id);
}
