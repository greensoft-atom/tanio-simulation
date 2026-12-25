package io.tanio.lobby.guild.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import javax.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuildRepository extends JpaRepository<Guild, Long> {

    /** SELECT ... FOR UPDATE: the first step of every change of a guild (database.md §5). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from Guild g where g.id = :id")
    Optional<Guild> lockById(@Param("id") Long id);

    /*
     * A tournament's marks (D186) change only by these updates of their two columns: the contest module locks the tournament first and
     * may have read the guild before, and a stale guild written back whole would undo a newer change of it.
     */

    /** The check-in: an active guild that doesn't play in another tournament now. @return 1, else 0 */
    @Modifying
    @Query("update Guild g set g.tournamentId = :contestId, g.tournamentUntil = :until where g.id = :guildId"
            + " and g.status = io.tanio.lobby.guild.domain.GuildStatus.ACTIVE"
            + " and (g.tournamentId is null or g.tournamentId = :contestId or g.tournamentUntil <= :now)")
    int enterTournament(@Param("guildId") long guildId, @Param("contestId") long contestId, @Param("until") Instant until,
            @Param("now") Instant now);

    /** The guild is out of the tournament, or withdrew. */
    @Modifying
    @Query("update Guild g set g.tournamentId = null, g.tournamentUntil = null where g.id = :guildId and g.tournamentId = :contestId")
    int leaveTournament(@Param("guildId") long guildId, @Param("contestId") long contestId);

    /** A running tournament (D190): its guilds that are busy for less than "soon" are busy until "until". */
    @Modifying
    @Query("update Guild g set g.tournamentUntil = :until where g.tournamentId = :contestId and g.tournamentUntil < :soon")
    int keepInTournament(@Param("contestId") long contestId, @Param("until") Instant until, @Param("soon") Instant soon);

    /** The end or the cancel of a tournament: every guild in it is free again. */
    @Modifying
    @Query("update Guild g set g.tournamentId = null, g.tournamentUntil = null where g.tournamentId = :contestId")
    int endTournament(@Param("contestId") long contestId);

    /** Read from the database, not from the persistence context. */
    @Query("select g.tournamentId from Guild g where g.id = :id")
    Optional<Long> tournamentIdOf(@Param("id") long id);

    @Query("select g.status from Guild g where g.id = :id")
    Optional<GuildStatus> statusOf(@Param("id") long id);

    /** Name and tag are compared without case and accents, like the unique keys. */
    boolean existsByName(String name);

    boolean existsByTag(String tag);

    /** Another guild has the name: a rename may change only the case or accents of its own. */
    boolean existsByNameAndIdNot(String name, long id);

    boolean existsByTagAndIdNot(String tag, long id);

    /** Guilds whose fee wasn't settled, for the job guild-fees (database.md §5). */
    List<Guild> findByStatusAndCreatedAtBeforeOrderById(GuildStatus status, Instant before);

    Optional<Guild> findFirstByLeaderIdAndStatus(long leaderId, GuildStatus status);

    /** Active guilds whose name or tag starts so, the biggest first. */
    @Query("select g from Guild g where g.status = io.tanio.lobby.guild.domain.GuildStatus.ACTIVE"
            + " and (g.name like :prefix escape '!' or g.tag like :prefix escape '!') order by g.level desc, g.memberCount desc, g.id")
    List<Guild> search(@Param("prefix") String prefix, Pageable limit);

    /**
     * Guilds whose numbers don't match their member rows, for the nightly check (database.md §11): an active guild has
     * member_count rows and one leader, the one of leader_id; a disbanded guild has none.
     */
    @Query(nativeQuery = true, value = "select g.id as guildId, g.status as status, g.member_count as memberCount,"
            + " count(m.account_id) as members, coalesce(sum(m.role = 'LEADER'), 0) as leaders,"
            + " coalesce(sum(m.role = 'LEADER' and m.account_id = g.leader_id), 0) as namedLeaders"
            + " from guild g left join guild_member m on m.guild_id = g.id where g.status <> 'CREATING'"
            + " group by g.id, g.status, g.member_count"
            + " having members <> g.member_count or g.status = 'ACTIVE' and (leaders <> 1 or namedLeaders <> 1)"
            + " order by g.id limit 100")
    List<Mismatch> mismatches();

    interface Mismatch {
        Long getGuildId();

        String getStatus();

        Long getMemberCount();

        Long getMembers();

        Long getLeaders();

        Long getNamedLeaders();
    }

    /** The ids of the guilds that have copies (active and disbanded, not CREATING) after this one, in the order of the primary key. */
    @Query("select g.id from Guild g where g.status <> io.tanio.lobby.guild.domain.GuildStatus.CREATING and g.id > :afterId order by g.id")
    List<Long> cardIdsAfter(@Param("afterId") long afterId, Pageable limit);

    /** For admins: every status, the newest first. */
    @Query("select g from Guild g where g.name like :prefix escape '!' or g.tag like :prefix escape '!' order by g.id desc")
    List<Guild> searchAll(@Param("prefix") String prefix, Pageable limit);
}
