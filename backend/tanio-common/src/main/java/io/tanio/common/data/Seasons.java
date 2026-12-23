package io.tanio.common.data;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;

/**
 * The seasons of the game (ranking.md §5.2, D47, D182): 28 game days each from the setting season.first-day, numbered 1, 2, … with
 * the keys S1, S2, …. ranking-service and the lobby each have the setting with the same value (the admin page sets both); a
 * SettingCheck of each service keeps it a Monday and fixes it once the service has season data.
 */
@Slf4j
public class Seasons {

    public static final String FIRST_DAY = "season.first-day";
    public static final String PREFIX = "S";
    public static final int DAYS = 28;

    private final Supplier<String> firstDay;
    private volatile long nextWarning;

    /** @param firstDay the setting season.first-day */
    public Seasons(Supplier<String> firstDay) {
        this.firstDay = firstDay;
    }

    /** @return the season of a game day: 0 before the first one, or while the setting isn't a date */
    public int number(LocalDate day) {
        LocalDate first;
        try {
            first = LocalDate.parse(firstDay.get());
        } catch (DateTimeParseException e) {
            // The admin API refuses such a value (problem), so it was written into the table by hand.
            complain("season.first-day isn't a date like \"2027-01-04\": " + firstDay.get() + ". Nothing counts in a season");
            return 0;
        }
        if (day.isBefore(first)) {
            return 0;
        }
        return (int) (ChronoUnit.DAYS.between(first, day) / DAYS + 1);
    }

    /** @return the first game day of season 1, 2, …; empty for 0 or while the setting isn't a date */
    public Optional<LocalDate> firstDayOf(int number) {
        if (number < 1) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDate.parse(firstDay.get()).plusDays((long) DAYS * (number - 1)));
        } catch (DateTimeParseException e) {
            complain("season.first-day isn't a date like \"2027-01-04\": " + firstDay.get() + ". Nothing counts in a season");
            return Optional.empty();
        }
    }

    /** @return the key of the season of a game day, empty before the first season */
    public Optional<String> key(LocalDate day) {
        int number = number(day);
        return number == 0 ? Optional.empty() : Optional.of(key(number));
    }

    public static String key(int number) {
        return PREFIX + number;
    }

    /** For the SettingCheck of a service: what is wrong with a new first day, or null. */
    public static String problem(String value) {
        LocalDate day;
        try {
            day = LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            return FIRST_DAY + " must be a date like \"2027-01-04\"";
        }
        if (day.getDayOfWeek() != DayOfWeek.MONDAY) {
            return FIRST_DAY + " must be a Monday, and " + day + " is a " + day.getDayOfWeek();
        }
        return null;
    }

    private void complain(String text) {
        long now = System.currentTimeMillis();
        if (now >= nextWarning) {
            nextWarning = now + 60_000;
            log.error(text);
        }
    }
}
