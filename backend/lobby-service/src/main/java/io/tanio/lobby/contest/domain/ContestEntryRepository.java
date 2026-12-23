package io.tanio.lobby.contest.domain;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContestEntryRepository extends JpaRepository<ContestEntry, ContestEntry.Key> {

    /** The placed guilds, best first. */
    List<ContestEntry> findByContestIdAndFinalPlaceNotNullOrderByFinalPlace(long contestId, Pageable limit);
}
