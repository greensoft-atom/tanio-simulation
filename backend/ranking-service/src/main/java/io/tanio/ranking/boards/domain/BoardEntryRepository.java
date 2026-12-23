package io.tanio.ranking.boards.domain;

import java.util.Date;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * The writes are single statements that MySQL runs atomically, so no row has to be locked first (ranking.md §3, §5.3).
 * reached_at is set before value: MySQL runs the assignments from left to right.
 */
public interface BoardEntryRepository extends JpaRepository<BoardEntry, BoardEntry.Key> {

    /** The best value of the period; of equal values the one reached first. */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO leaderboard_entry (board, mode, period_key, subject_id, value, reached_at)"
            + " VALUES (:board, :mode, :periodKey, :subjectId, :value, :reachedAt) AS new ON DUPLICATE KEY UPDATE"
            + " reached_at = CASE WHEN new.value > leaderboard_entry.value THEN new.reached_at"
            + " WHEN new.value = leaderboard_entry.value THEN LEAST(leaderboard_entry.reached_at, new.reached_at)"
            + " ELSE leaderboard_entry.reached_at END,"
            + " value = GREATEST(leaderboard_entry.value, new.value)")
    void keepBest(@Param("board") String board, @Param("mode") String mode, @Param("periodKey") String periodKey,
            @Param("subjectId") long subjectId, @Param("value") long value, @Param("reachedAt") Date reachedAt);

    /** The sum of the period; it was reached with the newest result, also when an older one arrives late. */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO leaderboard_entry (board, mode, period_key, subject_id, value, reached_at)"
            + " VALUES (:board, :mode, :periodKey, :subjectId, :value, :reachedAt) AS new ON DUPLICATE KEY UPDATE"
            + " reached_at = GREATEST(leaderboard_entry.reached_at, new.reached_at),"
            + " value = leaderboard_entry.value + new.value")
    void addUp(@Param("board") String board, @Param("mode") String mode, @Param("periodKey") String periodKey,
            @Param("subjectId") long subjectId, @Param("value") long value, @Param("reachedAt") Date reachedAt);

    /**
     * The top of a board, visible players only. The index gives the order, so MySQL stops after :limit rows. STRAIGHT_JOIN keeps
     * that order: on its own MySQL read every card first and sorted (0.4 s with 100,000 players instead of 1 ms). The tag of the guild
     * comes from a subquery per row: with a join MySQL took a hash join over the few guild cards, and then sorted all entries again.
     */
    @Query(nativeQuery = true, value = "SELECT e.subject_id AS accountId, e.value AS value, c.nickname AS nickname, c.tag AS tag,"
            + " c.avatar AS avatar, c.level AS level, (SELECT g.tag FROM guild_card g WHERE g.guild_id = c.guild_id) AS guildTag"
            + " FROM leaderboard_entry e STRAIGHT_JOIN player_card c ON c.account_id = e.subject_id"
            + " WHERE e.board = :board AND e.mode = :mode AND e.period_key = :periodKey AND c.hidden = FALSE"
            + " ORDER BY e.value DESC, e.reached_at, e.subject_id LIMIT :limit")
    List<BoardRow> top(@Param("board") String board, @Param("mode") String mode, @Param("periodKey") String periodKey,
            @Param("limit") int limit);

    /** All entries before this one, hidden ones too, at most :limit read: from the index alone (ranking.md §5.4). */
    @Query(nativeQuery = true, value = "SELECT COUNT(*) FROM (SELECT 1 FROM leaderboard_entry e"
            + " WHERE e.board = :board AND e.mode = :mode AND e.period_key = :periodKey AND (e.value > :value"
            + " OR e.value = :value AND (e.reached_at < :reachedAt OR e.reached_at = :reachedAt AND e.subject_id < :subjectId))"
            + " LIMIT :limit) x")
    long countBefore(@Param("board") String board, @Param("mode") String mode, @Param("periodKey") String periodKey,
            @Param("value") long value, @Param("reachedAt") Date reachedAt, @Param("subjectId") long subjectId, @Param("limit") long limit);

    /** Entries of banned players before this one. A deleted player has no entries (CardService), so only the banned are read. */
    @Query(nativeQuery = true, value = "SELECT COUNT(*) FROM player_card c STRAIGHT_JOIN leaderboard_entry e"
            + " ON e.board = :board AND e.mode = :mode AND e.period_key = :periodKey AND e.subject_id = c.account_id"
            + " WHERE c.deleted = FALSE AND c.hidden = TRUE AND (e.value > :value"
            + " OR e.value = :value AND (e.reached_at < :reachedAt OR e.reached_at = :reachedAt AND e.subject_id < :subjectId))")
    long countBannedBefore(@Param("board") String board, @Param("mode") String mode, @Param("periodKey") String periodKey,
            @Param("value") long value, @Param("reachedAt") Date reachedAt, @Param("subjectId") long subjectId);

    /** Every board, mode and period that has rows. MySQL reads only the start of the primary key (a loose index scan). */
    @Query(nativeQuery = true, value = "SELECT DISTINCT board, mode, period_key AS periodKey FROM leaderboard_entry")
    List<PeriodRow> periods();

    /** For the nightly purge: part of an old period. */
    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM leaderboard_entry WHERE board = :board AND mode = :mode"
            + " AND period_key = :periodKey LIMIT 5000")
    int deletePart(@Param("board") String board, @Param("mode") String mode, @Param("periodKey") String periodKey);

    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM leaderboard_entry WHERE board = :board AND mode = :mode"
            + " AND period_key = :periodKey AND subject_id = :subjectId")
    int deleteOne(@Param("board") String board, @Param("mode") String mode, @Param("periodKey") String periodKey,
            @Param("subjectId") long subjectId);
}
