package io.tanio.lobby.social.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BlockRepository extends JpaRepository<Block, Block.Key> {

    List<Block> findByAccountIdOrderByCreatedAtDesc(long accountId);

    long countByAccountId(long accountId);

    long countByBlockedAccountId(long blockedAccountId);

    /** True if one of the two blocked the other. */
    @Query("SELECT COUNT(b) > 0 FROM Block b WHERE b.accountId = :a AND b.blockedAccountId = :b OR b.accountId = :b AND b.blockedAccountId = :a")
    boolean eitherWay(@Param("a") long a, @Param("b") long b);

    /** The accounts that this account blocked, and those that blocked it. */
    @Query("SELECT CASE WHEN b.accountId = :a THEN b.blockedAccountId ELSE b.accountId END FROM Block b"
            + " WHERE b.accountId = :a OR b.blockedAccountId = :a")
    List<Long> blockedEitherWay(@Param("a") long accountId);

    @Modifying
    @Query("DELETE FROM Block b WHERE b.accountId = :accountId OR b.blockedAccountId = :accountId")
    int deleteAllOf(@Param("accountId") long accountId);
}
