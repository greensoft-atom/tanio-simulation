package io.tanio.lobby.guild.domain;

import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Read and written under the lock of the guild row. */
public interface GuildDailyRepository extends JpaRepository<GuildDaily, GuildDaily.Key> {

    @Query("select d.teamIncomeBlue from GuildDaily d where d.guildId = :guildId and d.gameDay = :day")
    Optional<Long> incomeOn(@Param("guildId") long guildId, @Param("day") LocalDate day);

    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO guild_daily (guild_id, game_day, team_income_blue, paid_matches)"
            + " VALUES (:guildId, :day, :blue, 1) AS new ON DUPLICATE KEY UPDATE"
            + " team_income_blue = guild_daily.team_income_blue + new.team_income_blue, paid_matches = guild_daily.paid_matches + 1")
    void addIncome(@Param("guildId") long guildId, @Param("day") LocalDate day, @Param("blue") long blue);
}
