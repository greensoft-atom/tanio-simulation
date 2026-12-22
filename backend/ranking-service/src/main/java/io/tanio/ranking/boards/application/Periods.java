package io.tanio.ranking.boards.application;

import io.tanio.common.data.GameDay;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;

/**
 * The periods of the boards (ranking.md §5.2): the game day, its ISO week, the season of 28 days from season.first-day, all time.
 * A result counts in the periods of its end, also when it arrives late.
 */
@Slf4j
public class Periods {

    public static final String DAY = "day";
    public static final String WEEK = "week";
    public static final String SEASON = "season";
    public static final String ALL = "all";
    public static final String SEASON_FIRST_DAY = "season.first-day";
    static final String SEASON_PREFIX = "S";
    static final int SEASON_DAYS = 28;

    private final GameDay gameDay;
    private final Supplier<String> seasonFirstDay;
    private volatile long nextWarning;

    /** @param seasonFirstDay the setting season.first-day (RankingConfig) */
    public Periods(GameDay gameDay, Supplier<String> seasonFirstDay) {
        this.gameDay = gameDay;
        this.seasonFirstDay = seasonFirstDay;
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

    /** ISO week with the ISO week-based year: 2027-01-01 is in 2026-W53. Keys of one format sort like their weeks. */
    static String weekKey(LocalDate day) {
        return String.format("%d-W%02d", day.get(IsoFields.WEEK_BASED_YEAR), day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
    }

    Optional<String> seasonKey(LocalDate day) {
        LocalDate first;
        try {
            first = LocalDate.parse(seasonFirstDay.get());
        } catch (DateTimeParseException e) {
            // The admin API refuses such a value (SeasonStartCheck), so it was written into the table by hand.
            complain("season.first-day isn't a date like \"2027-01-04\": " + seasonFirstDay.get() + ". Results don't count in a season");
            return Optional.empty();
        }
        if (day.isBefore(first)) {
            return Optional.empty();
        }
        return Optional.of(SEASON_PREFIX + (ChronoUnit.DAYS.between(first, day) / SEASON_DAYS + 1));
    }

    private void complain(String text) {
        long now = System.currentTimeMillis();
        if (now >= nextWarning) {
            nextWarning = now + 60_000;
            log.error(text);
        }
    }
}
