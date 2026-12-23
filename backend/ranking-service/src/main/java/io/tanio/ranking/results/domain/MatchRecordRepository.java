package io.tanio.ranking.results.domain;

import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MatchRecordRepository extends JpaRepository<MatchRecord, UUID> {

    /**
     * The match, if it isn't there yet. Every final life of a match brings the same match part, so the first one writes it; two
     * instances that take two final lives of one match at the same moment don't fail. Only a duplicate key is ignored, every other
     * problem still fails. Both ways lock the row to the commit (an insert, or the update of a duplicate key), so the final lives of
     * one match are stored one after the other (ResultService).
     */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO match_result (match_id, mode, guild_match_id, node, room_id, started_at, ended_at,"
            + " winner_team, end_reason, counted, players, received_at) VALUES (:matchId, :mode, :guildMatchId, :node, :roomId,"
            + " :startedAt, :endedAt, :winner, :endReason, :counted, :players, :receivedAt)"
            + " ON DUPLICATE KEY UPDATE match_id = match_result.match_id")
    void insertOnce(@Param("matchId") byte[] matchId, @Param("mode") String mode, @Param("guildMatchId") Long guildMatchId,
            @Param("node") int node, @Param("roomId") String roomId, @Param("startedAt") Date startedAt, @Param("endedAt") Date endedAt,
            @Param("winner") Integer winner, @Param("endReason") String endReason, @Param("counted") boolean counted,
            @Param("players") Integer players, @Param("receivedAt") Date receivedAt);

    /**
     * For the nightly check: counted matches and guild matches that ended in this time and have fewer final lives than they should,
     * as {match id, players, stored}. Their MatchRecorded never went to the lobby.
     */
    @Query(nativeQuery = true, value = "SELECT m.match_id, m.players, COUNT(p.account_id) FROM match_result m"
            + " JOIN match_participant p ON p.match_id = m.match_id WHERE m.ended_at >= :from AND m.ended_at < :to"
            + " AND (m.counted OR m.guild_match_id IS NOT NULL) AND m.players IS NOT NULL"
            + " GROUP BY m.match_id, m.players HAVING COUNT(p.account_id) < m.players"
            + " ORDER BY m.ended_at LIMIT 20")
    List<Object[]> incomplete(@Param("from") Date from, @Param("to") Date to);
}
