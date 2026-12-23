package io.tanio.lobby.contest.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContestMemberScoreRepository extends JpaRepository<ContestMemberScore, ContestMemberScore.Key> {

    /** Adds points for the guild of the player's first points in the contest; for another guild nothing changes. */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO contest_member_score (contest_id, account_id, guild_id, points)"
            + " VALUES (:contestId, :accountId, :guildId, :points) AS new ON DUPLICATE KEY UPDATE points ="
            + " IF(contest_member_score.guild_id = new.guild_id, contest_member_score.points + new.points, contest_member_score.points)")
    void add(@Param("contestId") long contestId, @Param("accountId") long accountId, @Param("guildId") long guildId,
            @Param("points") long points);

    /** The points of a guild: the sum of its best members (index contest_id, guild_id, points). */
    @Query(nativeQuery = true, value = "SELECT COALESCE(SUM(t.points), 0) FROM (SELECT points FROM contest_member_score"
            + " WHERE contest_id = :contestId AND guild_id = :guildId ORDER BY points DESC LIMIT :top) t")
    long topSum(@Param("contestId") long contestId, @Param("guildId") long guildId, @Param("top") int top);

    /** The players with points for a guild: a box each when the guild is placed. */
    @Query(nativeQuery = true, value = "SELECT account_id FROM contest_member_score WHERE contest_id = :contestId"
            + " AND guild_id = :guildId AND points > 0 ORDER BY account_id")
    List<Number> accountsOf(@Param("contestId") long contestId, @Param("guildId") long guildId);
}
