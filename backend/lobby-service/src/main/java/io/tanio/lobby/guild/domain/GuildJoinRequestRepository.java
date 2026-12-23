package io.tanio.lobby.guild.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import javax.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuildJoinRequestRepository extends JpaRepository<GuildJoinRequest, Long> {

    Optional<GuildJoinRequest> findByGuildIdAndAccountId(long guildId, long accountId);

    long countByAccountIdAndExpiresAtAfter(long accountId, Instant now);

    /** The open requests of a guild, oldest first. */
    List<GuildJoinRequest> findByGuildIdAndExpiresAtAfterOrderById(long guildId, Instant now);

    /** A player's open requests, newest first. */
    List<GuildJoinRequest> findByAccountIdAndExpiresAtAfterOrderByIdDesc(long accountId, Instant now);

    /** Only the guild id of the player's request: nothing is loaded before the guild's lock (database.md §5). */
    @Query("select r.guildId from GuildJoinRequest r where r.id = :id and r.accountId = :accountId")
    Optional<Long> guildIdOf(@Param("id") long id, @Param("accountId") long accountId);

    /** After the guild's lock: waits for a delete that isn't committed yet, for example of an account deleted at this moment. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from GuildJoinRequest r where r.id = :id")
    Optional<GuildJoinRequest> lockById(@Param("id") long id);

    /** A player joined a guild or was deleted: its requests are gone. */
    @Modifying
    @Query("delete from GuildJoinRequest r where r.accountId = :accountId")
    int deleteOf(@Param("accountId") long accountId);

    @Modifying
    @Query("delete from GuildJoinRequest r where r.guildId = :guildId")
    int deleteOfGuild(@Param("guildId") long guildId);
}
