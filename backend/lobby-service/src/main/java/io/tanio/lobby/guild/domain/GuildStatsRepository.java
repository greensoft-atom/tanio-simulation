package io.tanio.lobby.guild.domain;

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
}
