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

public interface GuildInviteRepository extends JpaRepository<GuildInvite, Long> {

    Optional<GuildInvite> findByGuildIdAndAccountId(long guildId, long accountId);

    /** The open invites of a guild, oldest first. */
    List<GuildInvite> findByGuildIdAndExpiresAtAfterOrderById(long guildId, Instant now);

    /** A player's open invites, newest first. */
    List<GuildInvite> findByAccountIdAndExpiresAtAfterOrderByIdDesc(long accountId, Instant now);

    /** Only the guild id of the player's invite: nothing is loaded before the guild's lock (database.md §5). */
    @Query("select i.guildId from GuildInvite i where i.id = :id and i.accountId = :accountId")
    Optional<Long> guildIdOf(@Param("id") long id, @Param("accountId") long accountId);

    /** After the guild's lock: waits for a delete that isn't committed yet. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from GuildInvite i where i.id = :id")
    Optional<GuildInvite> lockById(@Param("id") long id);

    @Modifying
    @Query("delete from GuildInvite i where i.accountId = :accountId")
    int deleteOf(@Param("accountId") long accountId);

    @Modifying
    @Query("delete from GuildInvite i where i.guildId = :guildId")
    int deleteOfGuild(@Param("guildId") long guildId);
}
