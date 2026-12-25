package io.tanio.lobby.guild.domain;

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

    /** A tournament (D186): the games of a slot of its bracket, the newest first (an admin's replay starts again from game 1). */
    List<GuildMatch> findByContestIdAndBracketRoundAndBracketSlotOrderByIdDesc(long contestId, int round, int slot, Pageable limit);

    /** A tournament (D186): the ids of its open games, to lock each before it is read. */
    @Query("select m.id from GuildMatch m where m.contestId = :contestId and m.status in :statuses order by m.id")
    List<Long> idsOfContest(@Param("contestId") long contestId, @Param("statuses") Collection<GuildMatchStatus> statuses);

    /** A tournament (D186): the ids of the open games of a slot, to lock each before it is read. */
    @Query("select m.id from GuildMatch m where m.contestId = :contestId and m.bracketRound = :round and m.bracketSlot = :slot"
            + " and m.status in :statuses order by m.id")
    List<Long> idsOfSlot(@Param("contestId") long contestId, @Param("round") int round, @Param("slot") int slot,
            @Param("statuses") Collection<GuildMatchStatus> statuses);

    /**
     * A tournament game stored by the lobby before its restart, still without a room (D186): VOID (START_FAILED). An update of just
     * these columns, and only while it is CREATED: the caller read the match before, and a stale match written back whole would undo
     * its timeout.
     */
    @Modifying
    @Query("update GuildMatch m set m.status = io.tanio.lobby.guild.domain.GuildMatchStatus.VOID, m.endReason = :reason,"
            + " m.endedAt = :now where m.id = :id and m.status = io.tanio.lobby.guild.domain.GuildMatchStatus.CREATED")
    int voidIfCreated(@Param("id") long id, @Param("reason") String reason, @Param("now") Instant now);

    long countByContestIdAndBracketRoundAndBracketSlotAndGameNo(long contestId, int round, int slot, int gameNo);

    /** For the box of a tournament (D186): the starters of the guild who played one of its games to the end. */
    @Query(nativeQuery = true, value = "SELECT DISTINCT p.account_id FROM guild_match_side s JOIN guild_match m ON m.id = s.guild_match_id"
            + " JOIN guild_match_player p ON p.guild_match_id = m.id AND p.team = s.team WHERE m.contest_id = :contestId"
            + " AND s.guild_id = :guildId AND m.status = 'FINISHED' AND p.played")
    List<Number> contestPlayersOf(@Param("contestId") long contestId, @Param("guildId") long guildId);

    /** Of these guilds, the ones with an open guild match. Few matches are open, so the status key finds them, then the sides. */
    @Query(nativeQuery = true, value = "SELECT DISTINCT s.guild_id FROM guild_match m JOIN guild_match_side s ON s.guild_match_id = m.id"
            + " WHERE m.status IN ('CREATED', 'RESERVED') AND s.guild_id IN (:guildIds)")
    List<Number> guildsWithOpenMatch(@Param("guildIds") Collection<Long> guildIds);

    /** For the admin: the guild matches of a guild, newest first, below an id. */
    @Query(nativeQuery = true, value = "SELECT m.* FROM guild_match m JOIN guild_match_side s ON s.guild_match_id = m.id"
            + " WHERE s.guild_id = :guildId AND m.id < :before ORDER BY m.id DESC LIMIT :rows")
    List<GuildMatch> ofGuild(@Param("guildId") long guildId, @Param("before") long before, @Param("rows") int rows);

    /**
     * For the nightly purge (D192): ended matches outside contests, made before the cut, oldest first. Forced to ix_created_at: with
     * few rows MySQL takes the contest key (contest_id IS NULL), which would read nearly every match.
     */
    @Query(nativeQuery = true, value = "SELECT id FROM guild_match FORCE INDEX (ix_created_at) WHERE created_at < :cut"
            + " AND contest_id IS NULL AND status IN ('FINISHED', 'VOID') ORDER BY created_at LIMIT :rows")
    List<Number> endedBefore(@Param("cut") Instant cut, @Param("rows") int rows);

    /** The purge's first lock, as every change of a guild match locks its row first: these, if still ended and outside contests. */
    @Query(nativeQuery = true, value = "SELECT id FROM guild_match WHERE id IN (:ids) AND contest_id IS NULL"
            + " AND status IN ('FINISHED', 'VOID') ORDER BY id FOR UPDATE")
    List<Number> lockEnded(@Param("ids") Collection<Long> ids);

    /** The purge's last step, after the players and the sides of these matches. */
    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM guild_match WHERE id IN (:ids)")
    int deleteByIds(@Param("ids") Collection<Long> ids);
}
