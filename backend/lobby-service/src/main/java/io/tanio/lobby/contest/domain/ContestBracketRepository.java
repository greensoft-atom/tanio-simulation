package io.tanio.lobby.contest.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContestBracketRepository extends JpaRepository<ContestBracket, ContestBracket.Key> {

    List<ContestBracket> findByContestIdOrderByRoundAscSlotAsc(long contestId);

    /**
     * The room reserve (D188): the slots of contests in this status whose next game is due by then and has no room yet (WAITING or
     * DUE), also those that wait for a guild: the room of a game that ends closes, and another mode may take its place.
     */
    @Query("select count(b) from ContestBracket b, Contest c where c.id = b.contestId and c.status = :status and b.status in :open"
            + " and b.startsAt <= :until")
    long countGamesDueBy(@Param("status") ContestStatus status, @Param("open") Collection<BracketStatus> open,
            @Param("until") Instant until);
}
