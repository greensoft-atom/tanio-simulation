package io.tanio.ranking.boards.domain;

import java.util.Date;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlayerCardRepository extends JpaRepository<PlayerCard, Long> {

    /** The level board: the index (hidden, level DESC, level_reached_at) plus the primary key gives this order without sorting. */
    @Query(nativeQuery = true, value = "SELECT account_id AS accountId, level AS value, nickname, tag, avatar, level"
            + " FROM player_card WHERE hidden = FALSE ORDER BY level DESC, level_reached_at, account_id LIMIT :limit")
    List<BoardRow> topLevels(@Param("limit") int limit);

    /** Visible cards before this one on the level board, at most :limit read, all from the same index. */
    @Query(nativeQuery = true, value = "SELECT COUNT(*) FROM (SELECT 1 FROM player_card WHERE hidden = FALSE AND (level > :level"
            + " OR level = :level AND (level_reached_at < :reachedAt OR level_reached_at = :reachedAt AND account_id < :accountId))"
            + " LIMIT :limit) x")
    long countBeforeLevel(@Param("level") int level, @Param("reachedAt") Date reachedAt, @Param("accountId") long accountId,
            @Param("limit") int limit);
}
