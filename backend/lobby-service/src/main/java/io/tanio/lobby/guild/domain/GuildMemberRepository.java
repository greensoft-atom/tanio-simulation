package io.tanio.lobby.guild.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuildMemberRepository extends JpaRepository<GuildMember, Long> {

    /**
     * Only the guild id: no member is loaded before the guild's lock, so the read after the lock is fresh. Hibernate would give the
     * copy it read before the lock again, without a change that was committed while this transaction waited (database.md §5).
     */
    @Query("select m.guildId from GuildMember m where m.accountId = :accountId")
    Optional<Long> guildIdOf(@Param("accountId") long accountId);

    /** The longest-serving first. */
    List<GuildMember> findByGuildIdOrderByJoinedAtAscAccountIdAsc(long guildId);

    /** The guilds of these accounts, without reading the members (read them after the lock of the guild: Guilds.lockMine). */
    @Query("select distinct m.guildId from GuildMember m where m.accountId in :accountIds order by m.guildId")
    List<Long> guildIdsOf(@Param("accountIds") Collection<Long> accountIds);

    List<GuildMember> findByGuildIdAndAccountIdIn(long guildId, Collection<Long> accountIds);

    long countByGuildIdAndRole(long guildId, GuildRole role);

    /** For the memory of the lobby (GuildDirectory): the members of all active guilds. */
    @Query("select m.accountId as accountId, m.guildId as guildId, m.role as role, g.tag as tag, m.joinedAt as joinedAt"
            + " from GuildMember m, Guild g"
            + " where m.guildId = g.id and g.status = io.tanio.lobby.guild.domain.GuildStatus.ACTIVE")
    List<ActiveMember> allActive();

    /** The same for some accounts. */
    @Query("select m.accountId as accountId, m.guildId as guildId, m.role as role, g.tag as tag, m.joinedAt as joinedAt"
            + " from GuildMember m, Guild g"
            + " where m.guildId = g.id and g.status = io.tanio.lobby.guild.domain.GuildStatus.ACTIVE and m.accountId in :accountIds")
    List<ActiveMember> activeOf(@Param("accountIds") Collection<Long> accountIds);

    /** A member of an active guild, with the tag of the guild. */
    interface ActiveMember {
        Long getAccountId();

        Long getGuildId();

        GuildRole getRole();

        String getTag();

        Instant getJoinedAt();
    }
}
