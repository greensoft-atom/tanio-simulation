package io.tanio.lobby.social.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FriendshipRepository extends JpaRepository<Friendship, Friendship.Key> {

    @Query("SELECT f.friendId FROM Friendship f WHERE f.accountId = :accountId")
    List<Long> friendIds(@Param("accountId") long accountId);

    long countByAccountId(long accountId);

    List<Friendship> findByAccountIdOrderByCreatedAtDesc(long accountId);

    /** @return the rows deleted: 2 if they were friends, else 0 */
    @Modifying
    @Query("DELETE FROM Friendship f WHERE f.accountId = :a AND f.friendId = :b OR f.accountId = :b AND f.friendId = :a")
    int deleteBetween(@Param("a") long a, @Param("b") long b);

    /** The own rows of a deleted account; the rows of its friends go with {@link #deleteTowards}. Both use the primary key. */
    @Modifying
    @Query("DELETE FROM Friendship f WHERE f.accountId = :accountId")
    int deleteFrom(@Param("accountId") long accountId);

    @Modifying
    @Query("DELETE FROM Friendship f WHERE f.accountId IN :friendIds AND f.friendId = :accountId")
    int deleteTowards(@Param("accountId") long accountId, @Param("friendIds") List<Long> friendIds);
}
