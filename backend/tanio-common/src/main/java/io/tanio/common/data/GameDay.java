package io.tanio.common.data;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.IsoFields;
import lombok.RequiredArgsConstructor;

/** The day of the game, for daily limits and quests. It changes at 00:00 in the time zone tanio.game-day.zone (D59). */
@RequiredArgsConstructor
public class GameDay {

    private final ZoneId zone;
    private final Clock clock;

    public LocalDate today() {
        return of(clock.instant());
    }

    public LocalDate of(Instant moment) {
        return moment.atZone(zone).toLocalDate();
    }

    /** When this game day begins: 00:00 in the game's time zone. */
    public Instant start(LocalDate day) {
        return day.atStartOfDay(zone).toInstant();
    }

    /** The ISO week of a game day with its week-based year: 2027-01-01 is in 2026-W53. Keys of one format sort like their weeks. */
    public static String weekKey(LocalDate day) {
        return String.format("%d-W%02d", day.get(IsoFields.WEEK_BASED_YEAR), day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
    }
}
