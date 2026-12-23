package io.tanio.ranking.boards.application;

import io.tanio.common.data.GameDay;
import io.tanio.common.data.Seasons;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The periods of the boards (ranking.md §5.2): the game day, its ISO week, the season of 28 days from season.first-day, all time.
 * A result counts in the periods of its end, also when it arrives late. The seasons are those of tanio-common (Seasons, D182).
 */
public class Periods {

    public static final String DAY = "day";
    public static final String WEEK = "week";
    public static final String SEASON = "season";
    public static final String ALL = "all";
    public static final String SEASON_FIRST_DAY = Seasons.FIRST_DAY;
    static final String SEASON_PREFIX = Seasons.PREFIX;

    private final GameDay gameDay;
    private final Seasons seasons;

    /** @param seasonFirstDay the setting season.first-day (RankingConfig) */
    public Periods(GameDay gameDay, Supplier<String> seasonFirstDay) {
        this.gameDay = gameDay;
        this.seasons = new Seasons(seasonFirstDay);
    }

    /** The keys of every period that this moment belongs to, in the fixed order day, week, season, all. */
    public List<String> keys(Instant at) {
        LocalDate day = gameDay.of(at);
        List<String> keys = new ArrayList<>();
        keys.add(dayKey(day));
        keys.add(weekKey(day));
        seasonKey(day).ifPresent(keys::add);
        keys.add(ALL);
        return keys;
    }

    /** @return empty for the season before season.first-day */
    public Optional<String> key(String period, Instant at) {
        LocalDate day = gameDay.of(at);
        switch (period) {
            case DAY:
                return Optional.of(dayKey(day));
            case WEEK:
                return Optional.of(weekKey(day));
            case SEASON:
                return seasonKey(day);
            case ALL:
                return Optional.of(ALL);
            default:
                throw new IllegalArgumentException("unknown period " + period);
        }
    }

    public LocalDate today() {
        return gameDay.today();
    }

    static String dayKey(LocalDate day) {
        return day.toString();
    }

    /** ISO week with the ISO week-based year (GameDay.weekKey, also the guild points of the lobby). */
    static String weekKey(LocalDate day) {
        return GameDay.weekKey(day);
    }

    Optional<String> seasonKey(LocalDate day) {
        return seasons.key(day);
    }
}
