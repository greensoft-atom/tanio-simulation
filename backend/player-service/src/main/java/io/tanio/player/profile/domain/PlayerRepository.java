package io.tanio.player.profile.domain;

import java.util.List;
import java.util.Optional;
import javax.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlayerRepository extends JpaRepository<Player, Long> {

    /** SELECT ... FOR UPDATE: two requests of the same player run one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Player p where p.accountId = :accountId")
    Optional<Player> lockById(@Param("accountId") Long accountId);

    /** Newest first. Without a tag: all with this name. The nickname may be only the beginning: "Tank%". */
    @Query("select p from Player p where p.nickname like :nickname escape '!' and (:tag is null or p.tag = :tag)"
            + " and p.accountId < :beforeId order by p.accountId desc")
    List<Player> search(@Param("nickname") String nickname, @Param("tag") Integer tag, @Param("beforeId") Long beforeId, Pageable limit);

    /** The tags that other players with this nickname have. Upper and lower case don't matter, like in the unique key. */
    @Query("select p.tag from Player p where p.nickname = :nickname and p.accountId <> :accountId")
    List<Integer> tagsOf(@Param("nickname") String nickname, @Param("accountId") Long accountId);
}
