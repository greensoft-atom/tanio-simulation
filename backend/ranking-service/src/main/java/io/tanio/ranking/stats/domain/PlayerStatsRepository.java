package io.tanio.ranking.stats.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlayerStatsRepository extends JpaRepository<PlayerStats, PlayerStats.Key> {

    /**
     * One result more: a life (games 1) and/or a win of a match (wins 1). A single statement, so two results of one player at the
     * same time both count.
     */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO player_stats (account_id, mode, games, wins, kills, deaths, best_score, play_seconds)"
            + " VALUES (:accountId, :mode, :games, :wins, :kills, :deaths, :score, :seconds) AS new ON DUPLICATE KEY UPDATE"
            + " games = player_stats.games + new.games, wins = player_stats.wins + new.wins, kills = player_stats.kills + new.kills,"
            + " deaths = player_stats.deaths + new.deaths, best_score = GREATEST(player_stats.best_score, new.best_score),"
            + " play_seconds = player_stats.play_seconds + new.play_seconds")
    void add(@Param("accountId") long accountId, @Param("mode") String mode, @Param("games") int games, @Param("wins") int wins,
            @Param("kills") int kills, @Param("deaths") int deaths, @Param("score") long score, @Param("seconds") int seconds);

    List<PlayerStats> findByAccountIdOrderByMode(Long accountId);
}
