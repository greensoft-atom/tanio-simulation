package io.tanio.lobby.guild.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuildStatsRepository extends JpaRepository<GuildStats, Long> {

    /** One match more; the row is made with the first (rating 1000 of season 0, none yet). */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO guild_stats (guild_id, matches, wins, kills, play_seconds, rating, rating_season)"
            + " VALUES (:guildId, 1, :wins, :kills, :seconds, 1000, 0) AS new ON DUPLICATE KEY UPDATE"
            + " matches = guild_stats.matches + 1, wins = guild_stats.wins + new.wins, kills = guild_stats.kills + new.kills,"
            + " play_seconds = guild_stats.play_seconds + new.play_seconds")
    void addMatch(@Param("guildId") long guildId, @Param("wins") int wins, @Param("kills") long kills, @Param("seconds") long seconds);

    /**
     * A rated war: the new rating, with the war's season (never an earlier one than stored, D182). Called after addMatch, so the row
     * exists; under the lock of the guild row.
     */
    @Modifying
    @Query(nativeQuery = true, value = "UPDATE guild_stats SET rating = :rating, rating_season = GREATEST(rating_season, :season),"
            + " ranked_wars = ranked_wars + 1 WHERE guild_id = :guildId")
    void rated(@Param("guildId") long guildId, @Param("rating") int rating, @Param("season") int season);

    /**
     * The rating board of a season: active guilds with a rated war, {guild id, effective rating, ranked wars}, the highest first. The
     * effective rating is the rule of GuildRatings.effective in SQL: season 0 counts as 1, then per season passed halfway back to
     * 1000, cut toward 0.
     */
    @Query(nativeQuery = true, value = "SELECT s.guild_id, CASE WHEN GREATEST(s.rating_season, 1) < :season THEN 1000"
            + " + TRUNCATE((s.rating - 1000) / POW(2, LEAST(:season - GREATEST(s.rating_season, 1), 20)), 0) ELSE s.rating END"
            + " AS effective, s.ranked_wars FROM guild_stats s JOIN guild g ON g.id = s.guild_id"
            + " WHERE s.ranked_wars > 0 AND g.status = 'ACTIVE' ORDER BY effective DESC, s.guild_id LIMIT :rows")
    List<Object[]> topRatings(@Param("season") int season, @Param("rows") int rows);

    /** For the check of season.first-day: a rating of a season was written. */
    boolean existsByRatingSeasonGreaterThan(int season);
}
