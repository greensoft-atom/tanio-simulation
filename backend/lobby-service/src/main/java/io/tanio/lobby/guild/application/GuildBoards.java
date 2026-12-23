package io.tanio.lobby.guild.application;

import io.tanio.common.data.GameDay;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildPointsRepository;
import io.tanio.lobby.guild.domain.GuildStatsRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
 * The guild boards (guild-battles.md §4, D165(6), D175) from the lobby's own tables: {@code rating} (active guilds with a rated war,
 * by Elo rating) and {@code week} (guild points of this game week). The top 100, read again after 30 s; the season board comes with
 * the seasons (Phase 5).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GuildBoards {

    public static final int ROWS = 100;
    static final Duration FRESH = Duration.ofSeconds(30);
    /** Weekly points are kept 13 weeks (database-schema.md §6.3). */
    static final int KEEP_WEEKS = 13;

    private final Guilds guilds;
    private final GuildStatsRepository stats;
    private final GuildPointsRepository points;
    private final GameDay gameDay;
    private final Transactions transactions;
    private final Clock clock;
    private final Map<String, GuildBoard> cache = new ConcurrentHashMap<>();

    @Value
    public static class GuildBoard {
        String board;
        /** The week of the week board (2026-W51); null for the rating. */
        String periodKey;
        List<Entry> entries;
        Instant readAt;
    }

    @Value
    public static class Entry {
        int rank;
        GuildBadge guild;
        /** The rating, or the points of the week. */
        long value;
        /** Rated wars: all of them, or of the week. */
        int rankedWars;
    }

    /** @param board rating or week */
    public GuildBoard board(String board) {
        if (!"rating".equals(board) && !"week".equals(board)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "board: rating or week");
        }
        Instant now = clock.instant();
        String week = GameDay.weekKey(gameDay.of(now));
        GuildBoard cached = cache.get(board);
        if (cached != null && now.isBefore(cached.getReadAt().plus(FRESH)) && (cached.getPeriodKey() == null
                || cached.getPeriodKey().equals(week))) {
            return cached;
        }
        GuildBoard fresh = transactions.run(() -> read(board, week, now));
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

    private GuildBoard read(String board, String week, Instant now) {
        boolean rating = "rating".equals(board);
        List<Object[]> rows = rating ? stats.topRatings(ROWS) : points.top(week, ROWS);
        List<Long> ids = rows.stream().map(r -> ((Number) r[0]).longValue()).collect(Collectors.toList());
        Map<Long, Guild> found = guilds.guilds.findAllById(ids).stream().collect(Collectors.toMap(Guild::getId, Function.identity()));
        List<Entry> entries = new ArrayList<>();
        for (Object[] row : rows) {
            long guildId = ((Number) row[0]).longValue();
            entries.add(new Entry(entries.size() + 1, GuildChallenges.badge(found, guildId), ((Number) row[1]).longValue(),
                    ((Number) row[2]).intValue()));
        }
        return new GuildBoard(board, rating ? null : week, entries, now);
    }
}
