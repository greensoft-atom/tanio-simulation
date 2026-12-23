package io.tanio.ranking.boards.domain;

import java.util.Date;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlayerCardRepository extends JpaRepository<PlayerCard, Long> {

    /**
     * The level board: the index (hidden, level DESC, level_reached_at) plus the primary key gives this order without sorting. The
     * tag of the guild comes from a subquery per row, as in {@link BoardEntryRepository#top}.
     */
    @Query(nativeQuery = true, value = "SELECT c.account_id AS accountId, c.level AS value, c.nickname AS nickname, c.tag AS tag,"
            + " c.avatar AS avatar, c.level AS level, (SELECT g.tag FROM guild_card g WHERE g.guild_id = c.guild_id) AS guildTag"
            + " FROM player_card c WHERE c.hidden = FALSE ORDER BY c.level DESC, c.level_reached_at, c.account_id LIMIT :limit")
    List<BoardRow> topLevels(@Param("limit") int limit);

    /** Visible cards before this one on the level board, at most :limit read, all from the same index. */
    @Query(nativeQuery = true, value = "SELECT COUNT(*) FROM (SELECT 1 FROM player_card WHERE hidden = FALSE AND (level > :level"
            + " OR level = :level AND (level_reached_at < :reachedAt OR level_reached_at = :reachedAt AND account_id < :accountId))"
            + " LIMIT :limit) x")
    long countBeforeLevel(@Param("level") int level, @Param("reachedAt") Date reachedAt, @Param("accountId") long accountId,
            @Param("limit") int limit);
}
