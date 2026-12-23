package io.tanio.lobby.social.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import javax.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlayerCardRepository extends JpaRepository<PlayerCard, Long> {

    /** SELECT ... FOR UPDATE: two changes between the same players run one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from PlayerCard c where c.accountId = :accountId")
    Optional<PlayerCard> lockById(@Param("accountId") Long accountId);

    /** The time when these players opened a socket or went OFFLINE (lobby.md §7). */
    @Modifying
    @Query("update PlayerCard c set c.lastSeenAt = :at where c.accountId in :accountIds")
    int seen(@Param("accountIds") Collection<Long> accountIds, @Param("at") Instant at);

    /**
     * An empty card (version 0, so not visible) for a player whose ProfileChanged hasn't arrived yet, so that it can be locked.
     * The event fills it later.
     */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT IGNORE INTO player_card (account_id, nickname, tag) VALUES (:accountId, '', 0)")
    int insertIfMissing(@Param("accountId") long accountId);

    /** The count of the joins and leaves of a player (D173), locked. Only these statements use guild_version: the entity hasn't it. */
    @Query(nativeQuery = true, value = "SELECT guild_version FROM player_card WHERE account_id = :accountId FOR UPDATE")
    Optional<Long> lockGuildVersion(@Param("accountId") long accountId);

    @Modifying
    @Query(nativeQuery = true, value = "UPDATE player_card SET guild_version = :version WHERE account_id = :accountId")
    int setGuildVersion(@Param("accountId") long accountId, @Param("version") long version);

    @Query(nativeQuery = true, value = "SELECT account_id AS accountId, guild_version AS version FROM player_card"
            + " WHERE account_id IN (:accountIds)")
    List<GuildVersion> guildVersions(@Param("accountIds") Collection<Long> accountIds);

    /** The cards with a count above 0 after this one, locked in the order of the primary key. */
    @Query(nativeQuery = true, value = "SELECT account_id AS accountId, guild_version AS version FROM player_card"
            + " WHERE account_id > :afterId AND guild_version > 0 ORDER BY account_id LIMIT :limit FOR UPDATE")
    List<GuildVersion> lockGuildVersionsAfter(@Param("afterId") long afterId, @Param("limit") int limit);

    interface GuildVersion {
        Long getAccountId();

        Long getVersion();
    }

    /**
     * Name#0042: the visible card with this name and tag. Players who blocked the caller are found too (D139): hiding them would
     * show the block to the one who was blocked.
     */
    @Query("select c from PlayerCard c where c.nickname = :nickname and c.tag = :tag and c.hidden = false and c.profileVersion > 0")
    List<PlayerCard> findByName(@Param("nickname") String nickname, @Param("tag") int tag);

    /** Visible cards whose nickname starts so, in the order of the index (nickname, tag). */
    @Query("select c from PlayerCard c where c.nickname like :prefix escape '!' and c.hidden = false and c.profileVersion > 0"
            + " and c.accountId <> :me order by c.nickname, c.tag")
    List<PlayerCard> search(@Param("prefix") String prefix, @Param("me") long me, Pageable limit);
}
