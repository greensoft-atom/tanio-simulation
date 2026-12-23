package io.tanio.lobby.guild.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import javax.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuildMatchRepository extends JpaRepository<GuildMatch, Long> {

    /** SELECT ... FOR UPDATE: the first step of every change of a guild match. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from GuildMatch m where m.id = :id")
    Optional<GuildMatch> lockById(@Param("id") Long id);

    /** For the timeout: matches still open after this moment. */
    List<GuildMatch> findByStatusInAndDeadlineAtBeforeOrderById(Collection<GuildMatchStatus> statuses, Instant before, Pageable limit);

    /** The open guild match of a starter, for a new ticket (the newest, if an old one wasn't ended yet). */
    @Query(nativeQuery = true, value = "SELECT m.* FROM guild_match m JOIN guild_match_player p ON p.guild_match_id = m.id"
            + " WHERE p.account_id = :accountId AND m.status = 'RESERVED' ORDER BY m.id DESC LIMIT 1")
    Optional<GuildMatch> openOf(@Param("accountId") long accountId);

    /** Rated wars of the two guilds since this moment (D165: at most 3 per game day). */
    @Query(nativeQuery = true, value = "SELECT COUNT(*) FROM guild_match m"
            + " JOIN guild_match_side a ON a.guild_match_id = m.id AND a.guild_id = :a"
            + " JOIN guild_match_side b ON b.guild_match_id = m.id AND b.guild_id = :b"
            + " WHERE m.rated AND m.status <> 'VOID' AND m.created_at >= :since")
    int ratedWarsSince(@Param("a") long a, @Param("b") long b, @Param("since") Instant since);

    /** Guild matches that paid the guild's treasury and ended in this time (D165: the first 10 per game day). */
    @Query(nativeQuery = true, value = "SELECT COUNT(*) FROM guild_match_side s JOIN guild_match m ON m.id = s.guild_match_id"
            + " WHERE s.guild_id = :guildId AND s.treasury_reward > 0 AND m.ended_at >= :from AND m.ended_at < :to")
    int paidOf(@Param("guildId") long guildId, @Param("from") Instant from, @Param("to") Instant to);

    /** For the close of a season (D184): a rated guild match made before the end is still open, so its result may still come. */
    boolean existsByRatedTrueAndStatusInAndCreatedAtBefore(Collection<GuildMatchStatus> statuses, Instant before);

    /** For the box of a season contest (D184): the starters of the guild who played a rated war that ended in this time. */
    @Query(nativeQuery = true, value = "SELECT DISTINCT p.account_id FROM guild_match_side s JOIN guild_match m ON m.id = s.guild_match_id"
            + " JOIN guild_match_player p ON p.guild_match_id = m.id AND p.team = s.team WHERE s.guild_id = :guildId AND m.rated"
            + " AND m.status = 'FINISHED' AND m.ended_at >= :from AND m.ended_at < :to AND p.played")
    List<Number> ratedPlayersOf(@Param("guildId") long guildId, @Param("from") Instant from, @Param("to") Instant to);

    /** For the admin: the guild matches of a guild, newest first, below an id. */
    @Query(nativeQuery = true, value = "SELECT m.* FROM guild_match m JOIN guild_match_side s ON s.guild_match_id = m.id"
            + " WHERE s.guild_id = :guildId AND m.id < :before ORDER BY m.id DESC LIMIT :rows")
    List<GuildMatch> ofGuild(@Param("guildId") long guildId, @Param("before") long before, @Param("rows") int rows);
}
