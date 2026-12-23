package io.tanio.lobby.guild.application;

import io.tanio.common.data.GameDay;
import io.tanio.common.data.Seasons;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildPointsRepository;
import io.tanio.lobby.guild.domain.GuildStatsRepository;
import io.tanio.lobby.guild.domain.GuildTier;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * The guild boards (guild-battles.md §4, §5.1, D165(6), D175, D182) from the lobby's own tables: {@code rating} (active guilds with a
 * rated war, by the Elo rating of this season), {@code week} and {@code season-points} (guild points of this game week or season).
 * The top 100 with their tiers, read again after 30 s.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GuildBoards {

    public static final String RATING = "rating";
    public static final String WEEK = "week";
    public static final String SEASON_POINTS = "season-points";
    public static final int ROWS = 100;
    static final Duration FRESH = Duration.ofSeconds(30);
    /** Weekly points are kept 13 weeks (database-schema.md §6.3). */
    static final int KEEP_WEEKS = 13;

    private final Guilds guilds;
    private final GuildStatsRepository stats;
    private final GuildPointsRepository points;
    private final GuildRatings ratings;
    private final GameDay gameDay;
    private final Seasons seasons;
    private final Transactions transactions;
    private final Clock clock;
    private final Map<String, GuildBoard> cache = new ConcurrentHashMap<>();

    @Value
    public static class GuildBoard {
        String board;
        /** The week (2026-W51) or the season (S3) of a points board; null for the rating, and for the season before the first. */
        String periodKey;
        List<Entry> entries;
        Instant readAt;
    }

    @Value
    public static class Entry {
        int rank;
        GuildBadge guild;
        /** The rating, or the points of the week or season. */
        long value;
        /** Rated wars: all of them, or those of the week or season that didn't end by forfeit. */
        int rankedWars;
        /** By the guild's rating of this season. */
        GuildTier tier;
    }

    /** @param board rating, week or season-points */
    public GuildBoard board(String board) {
        Instant now = clock.instant();
        LocalDate day = gameDay.of(now);
        int season = seasons.number(day);
        String period;
        if (RATING.equals(board)) {
            period = null;
        } else if (WEEK.equals(board)) {
            period = GameDay.weekKey(day);
        } else if (SEASON_POINTS.equals(board)) {
            period = season == 0 ? null : Seasons.key(season);
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "board: rating, week or season-points");
        }
        GuildBoard cached = cache.get(board);
        if (cached != null && now.isBefore(cached.getReadAt().plus(FRESH)) && Objects.equals(cached.getPeriodKey(), period)) {
            return cached;
        }
        GuildBoard fresh = transactions.run(() -> read(board, period, season, now));
        cache.put(board, fresh);
        return fresh;
    }

    /** Every night: weekly points older than 13 weeks go (the purge job of tanio-common needs a time column; they have a week). */
    @Scheduled(cron = "0 40 3 * * *", zone = "UTC")
    void purge() {
        String oldest = GameDay.weekKey(gameDay.of(clock.instant()).minusWeeks(KEEP_WEEKS));
        try {
            int removed = transactions.run(() -> points.purgeWeeks(oldest));
            if (removed > 0) {
                log.info("Guild boards: {} weekly rows before {} removed", removed, oldest);
            }
        } catch (RuntimeException e) {
            log.warn("Guild boards: the purge of weeks before {} failed, the next night tries again: {}", oldest, e.toString());
        }
    }

    private GuildBoard read(String board, String period, int season, Instant now) {
        boolean rating = RATING.equals(board);
        List<Object[]> rows = rating ? stats.topRatings(season, ROWS) : period == null ? Collections.emptyList() : points.top(period, ROWS);
        List<Long> ids = rows.stream().map(r -> ((Number) r[0]).longValue()).collect(Collectors.toList());
        Map<Long, Guild> found = guilds.guilds.findAllById(ids).stream().collect(Collectors.toMap(Guild::getId, Function.identity()));
        Map<Long, Integer> tierRatings = rating ? Collections.emptyMap() : ratings.of(ids, season);
        List<Entry> entries = new ArrayList<>();
        for (Object[] row : rows) {
            long guildId = ((Number) row[0]).longValue();
            long value = ((Number) row[1]).longValue();
            int tierRating = rating ? (int) value : tierRatings.get(guildId);
            entries.add(new Entry(entries.size() + 1, GuildChallenges.badge(found, guildId), value, ((Number) row[2]).intValue(),
                    GuildTier.of(tierRating)));
        }
        return new GuildBoard(board, period, entries, now);
    }
}
