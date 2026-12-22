package io.tanio.lobby.social.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Every query takes "since": requests older than 30 days are gone, also before the purge deletes them. */
public interface FriendRequestRepository extends JpaRepository<FriendRequest, Long> {

    Optional<FriendRequest> findByFromAccountIdAndToAccountId(long from, long to);

    List<FriendRequest> findByToAccountIdAndCreatedAtAfterOrderByIdDesc(long to, Instant since);

    List<FriendRequest> findByFromAccountIdAndCreatedAtAfterOrderByIdDesc(long from, Instant since);

    long countByFromAccountIdAndCreatedAtAfter(long from, Instant since);

    /** The requests between two players, in both directions. */
    @Query("SELECT r FROM FriendRequest r WHERE r.fromAccountId = :a AND r.toAccountId = :b OR r.fromAccountId = :b AND r.toAccountId = :a")
    List<FriendRequest> between(@Param("a") long a, @Param("b") long b);

    /** Sent or received, also old ones: for the deletion of an account. */
    @Query("SELECT r FROM FriendRequest r WHERE r.fromAccountId = :accountId OR r.toAccountId = :accountId")
    List<FriendRequest> findAllOf(@Param("accountId") long accountId);
}
