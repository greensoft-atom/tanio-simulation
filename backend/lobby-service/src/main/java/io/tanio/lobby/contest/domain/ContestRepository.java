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

    boolean existsBySeasonKey(String seasonKey);

    /** For the engine: contests of this type and status whose end has come, oldest end first. */
    List<Contest> findByTypeAndStatusAndEndsAtLessThanEqualOrderByEndsAt(ContestType type, ContestStatus status, Instant now,
            Pageable limit);

    /** For the check of season.first-day: the lobby made a season contest. */
    boolean existsByType(ContestType type);

    List<Contest> findByStatusOrderById(ContestStatus status, Pageable limit);

    /** For the players: the published contests that run or come. */
    List<Contest> findByStatusInAndPublishedAtIsNotNullOrderByStartsAtAscIdAsc(Collection<ContestStatus> statuses);

    /** For the players: the published contests that ended, the last end first. */
    List<Contest> findByStatusInAndPublishedAtIsNotNullOrderByEndsAtDescIdDesc(Collection<ContestStatus> statuses, Pageable limit);

    /** For the admin: the newest contests below an id. */
    List<Contest> findByIdLessThanOrderByIdDesc(long before, Pageable limit);
}
