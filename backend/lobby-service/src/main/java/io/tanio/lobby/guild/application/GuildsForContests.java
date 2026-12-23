package io.tanio.lobby.guild.application;

import io.tanio.common.error.ApiException;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildMatchRepository;
import io.tanio.lobby.guild.domain.GuildMatchStatus;
import io.tanio.lobby.guild.domain.GuildMember;
import io.tanio.lobby.guild.domain.GuildMemberRepository;
import io.tanio.lobby.guild.domain.GuildPoints;
import io.tanio.lobby.guild.domain.GuildPointsRepository;
import io.tanio.lobby.guild.domain.GuildRepository;
import io.tanio.lobby.guild.domain.GuildStatus;
import io.tanio.lobby.guild.domain.GuildTier;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * What the contests (module contest, D184 to D186) read of the guilds: the order of a season, the guild matches of a season, members,
 * badges, active guilds, ratings; in the caller's transaction if it has one. It writes only the tournament marks of a guild (its two
 * columns, {@link #enterTournament}, {@link #leaveTournament}, {@link #endTournament}) and takes the guild's lock for the counting of
 * points events ({@link #lockForPoints}); the treasury income is {@link GuildTreasury#contestPrize}.
 */
@Service
@RequiredArgsConstructor
public class GuildsForContests {

    private static final List<GuildMatchStatus> OPEN = Arrays.asList(GuildMatchStatus.CREATED, GuildMatchStatus.RESERVED);

    private final GuildPointsRepository points;
    private final GuildMatchRepository matches;
    private final GuildMemberRepository members;
    private final GuildRepository guilds;
    private final GuildRatings ratings;

    /** A guild's row of a season: its rating after its last rated war of the season, and its ranked wars in it. */
    @Value
    public static class SeasonRow {
        long guildId;
        int rating;
        int rankedWars;

        public GuildTier tier() {
            return GuildTier.of(rating);
        }
    }

    /**
     * The order of a season contest (guild-battles.md §5.1): the active guilds with a season rating and at least minWars ranked wars,
     * by the rating, then more ranked wars, then the guild id.
     *
     * @param limit 0: all
     */
    public List<SeasonRow> seasonOrder(String season, int minWars, int limit) {
        Pageable rows = limit == 0 ? Pageable.unpaged() : PageRequest.of(0, limit);
        return points.seasonOrder(season, minWars, rows).stream().map(GuildsForContests::row).collect(Collectors.toList());
    }

    /** The season rows of these guilds that exist (also of guilds that are gone), by guild id. */
    public Map<Long, SeasonRow> seasonRows(String season, Collection<Long> guildIds) {
        List<GuildPoints.Key> keys = guildIds.stream().map(id -> new GuildPoints.Key(id, season)).collect(Collectors.toList());
        return points.findAllById(keys).stream().filter(p -> p.getRating() != null).map(GuildsForContests::row)
                .collect(Collectors.toMap(SeasonRow::getGuildId, Function.identity()));
    }

    /** A rated guild match made before this moment is still open (CREATED or RESERVED): its result may still change a rating. */
    public boolean openRatedMatchMadeBefore(Instant moment) {
        return matches.existsByRatedTrueAndStatusInAndCreatedAtBefore(OPEN, moment);
    }

    /** The guild's starters who played a rated guild match that FINISHED in [from, to). */
    public List<Long> ratedPlayers(long guildId, Instant from, Instant to) {
        return matches.ratedPlayersOf(guildId, from, to).stream().map(Number::longValue).collect(Collectors.toList());
    }

    /**
     * For a points event (D185): locks the guild's row (as the guild exp does for the same life) and says whether the player's life
     * counts for it: an active guild of at least this level, and the player a member of it since joinedBy and still.
     */
    public boolean lockForPoints(long guildId, long accountId, Instant joinedBy, int minLevel) {
        Guild guild = guilds.lockById(guildId).filter(Guild::isActive).orElse(null);
        if (guild == null || guild.getLevel() < minLevel) {
            return false;
        }
        return members.findById(accountId).filter(m -> m.getGuildId() == guildId && !m.getJoinedAt().isAfter(joinedBy)).isPresent();
    }

    /** Which of these guilds are active. */
    public Set<Long> activeOf(Collection<Long> guildIds) {
        return guilds.findAllById(guildIds).stream().filter(Guild::isActive).map(Guild::getId).collect(Collectors.toSet());
    }

    /** A player's place in an active guild: the guild, whether they lead it (leader or a vice), its level. */
    @Value
    public static class Place {
        long guildId;
        boolean leads;
        int level;
    }

    public Optional<Place> placeOf(long accountId) {
        return members.findById(accountId).flatMap(m -> guilds.findById(m.getGuildId()).filter(Guild::isActive)
                .map(g -> new Place(g.getId(), m.getRole().leads(), g.getLevel())));
    }

    /** When these players joined the guild; one who isn't a member of it is missing. */
    public Map<Long, Instant> joinedAt(long guildId, Collection<Long> accountIds) {
        return members.findByGuildIdAndAccountIdIn(guildId, accountIds).stream()
                .collect(Collectors.toMap(GuildMember::getAccountId, GuildMember::getJoinedAt));
    }

    /** The ratings of these guilds in the season of this moment (D182): 1,000 before their first rated war. */
    public Map<Long, Integer> ratings(Collection<Long> guildIds, Instant at) {
        return ratings.of(guildIds, ratings.season(at));
    }

    /**
     * The check-in of a tournament (D186): it is busy in the tournament (no queue, no challenge) until it is out or this time. An
     * update of the two columns only (see {@link GuildRepository#enterTournament}). @return false for a guild that is gone
     * @throws ApiException GUILD_IN_TOURNAMENT if it checked in to another tournament that goes on
     */
    public boolean enterTournament(long guildId, long contestId, Instant until, Instant now) {
        if (guilds.enterTournament(guildId, contestId, until, now) == 1) {
            return true;
        }
        if (!guilds.statusOf(guildId).filter(GuildStatus.ACTIVE::equals).isPresent()) {
            return false;
        }
        Long other = guilds.tournamentIdOf(guildId).orElse(null);
        throw new ApiException(HttpStatus.CONFLICT, "GUILD_IN_TOURNAMENT", "The guild plays in tournament " + other
                + ": it can't check in to another one");
    }

    /** The guild is out of the tournament, or withdrew: it may queue and challenge again. */
    public void leaveTournament(long guildId, long contestId) {
        guilds.leaveTournament(guildId, contestId);
    }

    /** The end or the cancel of a tournament: every guild in it is free again. @return how many */
    public int endTournament(long contestId) {
        return guilds.endTournament(contestId);
    }

    /** The guild of a player, if it is in one. */
    public Optional<Long> guildOf(long accountId) {
        return members.guildIdOf(accountId);
    }

    /** The members of a guild (none for a guild that is gone). */
    public List<Long> members(long guildId) {
        return members.findByGuildIdOrderByJoinedAtAscAccountIdAsc(guildId).stream().map(GuildMember::getAccountId)
                .collect(Collectors.toList());
    }

    /** The badges of these guilds; one that isn't found any more is "?". */
    public Map<Long, GuildBadge> badges(Collection<Long> guildIds) {
        Map<Long, Guild> found = guilds.findAllById(guildIds).stream().collect(Collectors.toMap(Guild::getId, Function.identity()));
        Map<Long, GuildBadge> out = new HashMap<>();
        for (Long id : guildIds) {
            Guild g = found.get(id);
            out.put(id, g == null ? GuildBadge.unknown(id) : GuildBadge.of(g));
        }
        return out;
    }

    private static SeasonRow row(GuildPoints p) {
        return new SeasonRow(p.getGuildId(), p.getRating(), p.getRankedWars());
    }
}
