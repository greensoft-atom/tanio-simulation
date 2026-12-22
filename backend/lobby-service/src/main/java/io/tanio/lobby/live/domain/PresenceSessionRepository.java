package io.tanio.lobby.live.domain;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PresenceSessionRepository extends JpaRepository<PresenceSession, Long> {

    @Modifying
    @Query("update PresenceSession s set s.disconnectedAt = :at, s.disconnectReason = :reason where s.id = :id and s.disconnectedAt is null")
    int close(@Param("id") long id, @Param("at") Instant at, @Param("reason") String reason);

    /** At the start and the stop of the lobby: every socket of the last run is gone. */
    @Modifying
    @Query("update PresenceSession s set s.disconnectedAt = :at, s.disconnectReason = :reason where s.disconnectedAt is null")
    int closeAllOpen(@Param("at") Instant at, @Param("reason") String reason);
}
