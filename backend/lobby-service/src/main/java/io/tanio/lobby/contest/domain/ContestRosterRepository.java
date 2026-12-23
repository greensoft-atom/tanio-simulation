package io.tanio.lobby.contest.domain;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContestRosterRepository extends JpaRepository<ContestRoster, ContestRoster.Key> {

    /** A guild's roster in its order: the first playersPerSide, then the substitutes. */
    List<ContestRoster> findByContestIdAndGuildIdOrderBySubstituteAscAccountIdAsc(long contestId, long guildId);

    List<ContestRoster> findByContestIdOrderByGuildIdAscSubstituteAscAccountIdAsc(long contestId);

    /** Who of these players is on a roster of the tournament already. */
    List<ContestRoster> findByContestIdAndAccountIdIn(long contestId, Collection<Long> accountIds);

    @Modifying
    @Query("delete from ContestRoster r where r.contestId = :contestId and r.guildId = :guildId")
    int deleteRoster(@Param("contestId") long contestId, @Param("guildId") long guildId);
}
