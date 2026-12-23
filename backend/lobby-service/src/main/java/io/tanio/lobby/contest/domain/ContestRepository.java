package io.tanio.lobby.contest.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import javax.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContestRepository extends JpaRepository<Contest, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Contest c where c.id = :id")
    Optional<Contest> lockById(@Param("id") Long id);

    /** The type of a published contest, as a value: no entity in the persistence context before its lock. */
    @Query("select c.type from Contest c where c.id = :id and c.publishedAt is not null")
    Optional<ContestType> publishedTypeOf(@Param("id") long id);

    boolean existsBySeasonKey(String seasonKey);

    /** For the engine: contests of this type and status whose end has come, oldest end first. */
    List<Contest> findByTypeAndStatusAndEndsAtLessThanEqualOrderByEndsAt(ContestType type, ContestStatus status, Instant now,
            Pageable limit);

    /** A running points event, as the counting reads it: its other columns aren't read, so a row changed by hand can't stop it. */
    interface RunningPoints {
        Long getId();

        Instant getStartsAt();

        Instant getEndsAt();

        int getMinGuildLevel();

        String getRules();
    }

    /** For the counting of points events: the running ones. */
    @Query("select c.id as id, c.startsAt as startsAt, c.endsAt as endsAt, c.minGuildLevel as minGuildLevel, c.rules as rules"
            + " from Contest c where c.type = io.tanio.lobby.contest.domain.ContestType.POINTS"
            + " and c.status = io.tanio.lobby.contest.domain.ContestStatus.RUNNING order by c.id")
    List<RunningPoints> runningPoints();

    /**
     * The status as it is now, with a shared lock: a close that runs now (it locks the row) is waited for, and none starts before the
     * caller's transaction ends.
     */
    @Query(nativeQuery = true, value = "SELECT status FROM contest WHERE id = :id FOR SHARE")
    String statusForShare(@Param("id") long id);

    /** Tournaments in registration whose seating is due (5 minutes before the start), the earliest first. */
    List<Contest> findByTypeAndStatusAndStartsAtLessThanEqualOrderByStartsAt(ContestType type, ContestStatus status, Instant at,
            Pageable limit);

    /** For the check of season.first-day: the lobby made a season contest. */
    boolean existsByType(ContestType type);

    List<Contest> findByStatusOrderById(ContestStatus status, Pageable limit);

    /** For the tournament runs: the running tournaments. */
    List<Contest> findByTypeAndStatusOrderById(ContestType type, ContestStatus status, Pageable limit);

    /** For the players: the published contests that run or come. */
    List<Contest> findByStatusInAndPublishedAtIsNotNullOrderByStartsAtAscIdAsc(Collection<ContestStatus> statuses);

    /** For the players: the published contests that ended, the last end first. */
    List<Contest> findByStatusInAndPublishedAtIsNotNullOrderByEndsAtDescIdDesc(Collection<ContestStatus> statuses, Pageable limit);

    /** For the admin: the newest contests below an id. */
    List<Contest> findByIdLessThanOrderByIdDesc(long before, Pageable limit);
}
