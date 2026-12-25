package io.tanio.lobby.guild.domain;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuildPointsRepository extends JpaRepository<GuildPoints, GuildPoints.Key> {

    /**
     * The points of a guild match in the period (0 for a loss by forfeit), and the ranked wars it adds: 1 for a rated war that didn't
     * end by forfeit, else 0 (D182).
     */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO guild_points (guild_id, period_key, points, ranked_wars)"
            + " VALUES (:guildId, :period, :points, :wars) AS new ON DUPLICATE KEY UPDATE"
            + " points = guild_points.points + new.points, ranked_wars = guild_points.ranked_wars + new.ranked_wars")
    void add(@Param("guildId") long guildId, @Param("period") String period, @Param("points") long points, @Param("wars") int wars);

    /** A rated war on its season row: as add, and the guild's rating after it (the last war of the season wins, D182). */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO guild_points (guild_id, period_key, points, ranked_wars, rating)"
            + " VALUES (:guildId, :period, :points, :wars, :rating) AS new ON DUPLICATE KEY UPDATE"
            + " points = guild_points.points + new.points, ranked_wars = guild_points.ranked_wars + new.ranked_wars, rating = new.rating")
    void addRated(@Param("guildId") long guildId, @Param("period") String period, @Param("points") long points, @Param("wars") int wars,
            @Param("rating") int rating);

    /** For the check of season.first-day: a season row was written (week keys start with the year). */
    boolean existsByPeriodKeyStartingWith(String prefix);

    /** The board of a period: active guilds with points, {guild id, points, ranked wars}, the most first. */
    @Query(nativeQuery = true, value = "SELECT p.guild_id, p.points, p.ranked_wars FROM guild_points p JOIN guild g ON g.id = p.guild_id"
            + " WHERE p.period_key = :period AND p.points > 0 AND g.status = 'ACTIVE' ORDER BY p.points DESC, p.guild_id LIMIT :rows")
    List<Object[]> top(@Param("period") String period, @Param("rows") int rows);

    /**
     * The order of a season contest (D184): the season rows of active guilds with a season rating and at least minWars ranked wars,
     * by the rating, then more ranked wars, then the guild id.
     */
    @Query("select p from GuildPoints p, Guild g where g.id = p.guildId and g.status = io.tanio.lobby.guild.domain.GuildStatus.ACTIVE"
            + " and p.periodKey = :season and p.rankedWars >= :minWars and p.rating is not null"
            + " order by p.rating desc, p.rankedWars desc, p.guildId")
    List<GuildPoints> seasonOrder(@Param("season") String season, @Param("minWars") int minWars, Pageable limit);

    /** Weekly rows are kept 13 weeks (database.md §7); week keys sort like their weeks, and season keys (S3) after them. */
    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM guild_points WHERE period_key LIKE '____-W__' AND period_key < :oldest LIMIT :rows")
    int purgeWeeks(@Param("oldest") String oldest, @Param("rows") int rows);
}
