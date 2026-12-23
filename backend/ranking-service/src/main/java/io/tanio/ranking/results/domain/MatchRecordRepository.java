package io.tanio.ranking.results.domain;

import java.util.Date;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MatchRecordRepository extends JpaRepository<MatchRecord, UUID> {

    /**
     * The match, if it isn't there yet. Every final life of a match brings the same match part, so the first one writes it; two
     * instances that take two final lives of one match at the same moment don't fail. Only a duplicate key is ignored, every other
     * problem still fails.
     */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO match_result (match_id, mode, node, room_id, started_at, ended_at, winner_team,"
            + " end_reason, counted, received_at) VALUES (:matchId, :mode, :node, :roomId, :startedAt, :endedAt, :winner, :endReason,"
            + " :counted, :receivedAt) ON DUPLICATE KEY UPDATE match_id = match_result.match_id")
    void insertOnce(@Param("matchId") byte[] matchId, @Param("mode") String mode, @Param("node") int node,
            @Param("roomId") String roomId, @Param("startedAt") Date startedAt, @Param("endedAt") Date endedAt,
            @Param("winner") Integer winner, @Param("endReason") String endReason, @Param("counted") boolean counted,
            @Param("receivedAt") Date receivedAt);
}
