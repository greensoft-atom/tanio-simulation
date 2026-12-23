package io.tanio.lobby.guild.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import javax.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuildChallengeRepository extends JpaRepository<GuildChallenge, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from GuildChallenge c where c.id = :id")
    Optional<GuildChallenge> lockById(@Param("id") Long id);

    @Query("select count(c) from GuildChallenge c where c.fromGuildId = :guildId"
            + " and c.status = io.tanio.lobby.guild.domain.GuildChallengeStatus.OPEN and c.expiresAt > :now")
    int openFrom(@Param("guildId") long guildId, @Param("now") Instant now);

    @Query("select count(c) > 0 from GuildChallenge c where c.fromGuildId = :from and c.toGuildId = :to"
            + " and c.status = io.tanio.lobby.guild.domain.GuildChallengeStatus.OPEN and c.expiresAt > :now")
    boolean isOpen(@Param("from") long from, @Param("to") long to, @Param("now") Instant now);

    /** The open challenges that the guild sent or got, oldest first. */
    @Query("select c from GuildChallenge c where (c.fromGuildId = :guildId or c.toGuildId = :guildId)"
            + " and c.status = io.tanio.lobby.guild.domain.GuildChallengeStatus.OPEN and c.expiresAt > :now order by c.id")
    List<GuildChallenge> openOf(@Param("guildId") long guildId, @Param("now") Instant now);

    List<GuildChallenge> findByGuildMatchId(long guildMatchId);

    /** The challenges that the guild sent since then, of any status. */
    long countByFromGuildIdAndCreatedAtAfter(long fromGuildId, Instant after);

    /** For the job: challenges that ran out but are still OPEN. */
    List<GuildChallenge> findByStatusAndExpiresAtBeforeOrderById(GuildChallengeStatus status, Instant before, Pageable limit);

    /** For the admin: the newest challenges that the guild sent or got. */
    @Query("select c from GuildChallenge c where c.fromGuildId = :guildId or c.toGuildId = :guildId order by c.id desc")
    List<GuildChallenge> ofGuild(@Param("guildId") long guildId, Pageable limit);
}
