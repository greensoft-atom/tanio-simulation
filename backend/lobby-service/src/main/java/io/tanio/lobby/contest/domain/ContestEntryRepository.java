package io.tanio.lobby.contest.domain;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContestEntryRepository extends JpaRepository<ContestEntry, ContestEntry.Key> {

    /** A tournament: the entries in the order of registration (who registered first takes a place first). */
    List<ContestEntry> findByContestIdOrderByRegisteredAtAscGuildIdAsc(long contestId);

    long countByContestId(long contestId);

    /** A tournament before its seating: the checked-in entries, for the room reserve (D188). */
    long countByContestIdAndStatus(long contestId, ContestEntryStatus status);

    /** A cancelled tournament: every entry is out. */
    @Modifying
    @Query("update ContestEntry e set e.status = io.tanio.lobby.contest.domain.ContestEntryStatus.OUT where e.contestId = :contestId")
    int outAll(@Param("contestId") long contestId);

    /** The placed guilds, best first. */
    List<ContestEntry> findByContestIdAndFinalPlaceNotNullOrderByFinalPlace(long contestId, Pageable limit);

    /** The first places, best first: a tournament has two of the 3rd place. */
    List<ContestEntry> findByContestIdAndFinalPlaceLessThanEqualOrderByFinalPlaceAscGuildIdAsc(long contestId, int place);

    /** A points event: the guilds with points, the most first (index contest_id, points). */
    List<ContestEntry> findByContestIdAndPointsGreaterThanOrderByPointsDescGuildIdAsc(long contestId, long points, Pageable limit);

    /** A points event: how many guilds have more points, for a place beyond the first 100. */
    long countByContestIdAndPointsGreaterThan(long contestId, long points);

    /** A points event: how many guilds have as many points and come first by their id. */
    long countByContestIdAndPointsAndGuildIdLessThan(long contestId, long points, long guildId);

    /** The first points of a guild in a points event; the caller holds the guild's lock, so nobody else writes the row now. */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT IGNORE INTO contest_entry (contest_id, guild_id, status, points, registered_at)"
            + " VALUES (:contestId, :guildId, 'ACTIVE', 0, :now)")
    void open(@Param("contestId") long contestId, @Param("guildId") long guildId, @Param("now") Instant now);

    @Modifying
    @Query(nativeQuery = true, value = "UPDATE contest_entry SET points = :points WHERE contest_id = :contestId AND guild_id = :guildId")
    void setPoints(@Param("contestId") long contestId, @Param("guildId") long guildId, @Param("points") long points);
}
