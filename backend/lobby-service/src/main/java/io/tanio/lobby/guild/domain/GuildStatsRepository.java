package io.tanio.lobby.guild.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuildStatsRepository extends JpaRepository<GuildStats, Long> {

    /** One match more; the row is made with the first (rating 1000 of season 0 until Guild War). */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO guild_stats (guild_id, matches, wins, kills, play_seconds, rating, rating_season)"
            + " VALUES (:guildId, 1, :wins, :kills, :seconds, 1000, 0) AS new ON DUPLICATE KEY UPDATE"
            + " matches = guild_stats.matches + 1, wins = guild_stats.wins + new.wins, kills = guild_stats.kills + new.kills,"
            + " play_seconds = guild_stats.play_seconds + new.play_seconds")
    void addMatch(@Param("guildId") long guildId, @Param("wins") int wins, @Param("kills") long kills, @Param("seconds") long seconds);

    /** The rating of a guild; 1000 without a row. */
    @Query("select s.rating from GuildStats s where s.guildId = :guildId")
    Optional<Integer> ratingOf(@Param("guildId") long guildId);

    /** A rated war: the new rating. Called after addMatch, so the row exists; under the lock of the guild row. */
    @Modifying
    @Query(nativeQuery = true, value = "UPDATE guild_stats SET rating = :rating, ranked_wars = ranked_wars + 1 WHERE guild_id = :guildId")
    void rated(@Param("guildId") long guildId, @Param("rating") int rating);

    /** The rating board: active guilds with a rated war, {guild id, rating, ranked wars}, the highest first. */
    @Query(nativeQuery = true, value = "SELECT s.guild_id, s.rating, s.ranked_wars FROM guild_stats s JOIN guild g ON g.id = s.guild_id"
            + " WHERE s.ranked_wars > 0 AND g.status = 'ACTIVE' ORDER BY s.rating DESC, s.guild_id LIMIT :rows")
    List<Object[]> topRatings(@Param("rows") int rows);
}
