package io.tanio.lobby.guild.domain;

import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Two guilds may pay the same account at the same moment, each under its own guild lock: the row of the account and day is the lock
 * of the daily limit. {@link #ensure} makes and locks it, {@link #add} adds only within the limit.
 */
public interface GuildPayoutDailyRepository extends JpaRepository<GuildPayoutDaily, GuildPayoutDaily.Key> {

    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO guild_payout_daily (account_id, game_day, blue) VALUES (:accountId, :day, 0)"
            + " ON DUPLICATE KEY UPDATE blue = guild_payout_daily.blue")
    void ensure(@Param("accountId") long accountId, @Param("day") LocalDate day);

    @Query("select d.blue from GuildPayoutDaily d where d.accountId = :accountId and d.gameDay = :day")
    Optional<Long> blueOn(@Param("accountId") long accountId, @Param("day") LocalDate day);

    /** @return 1 if added, 0 if it would go above the limit */
    @Modifying
    @Query(nativeQuery = true, value = "UPDATE guild_payout_daily SET blue = blue + :blue"
            + " WHERE account_id = :accountId AND game_day = :day AND blue + :blue <= :cap")
    int add(@Param("accountId") long accountId, @Param("day") LocalDate day, @Param("blue") long blue, @Param("cap") long cap);
}
