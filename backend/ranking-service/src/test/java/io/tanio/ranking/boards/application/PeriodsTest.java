package io.tanio.ranking.boards.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.common.data.GameDay;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The keys of the periods (ranking.md §5.2) at the edges of weeks, years, seasons and game days. */
class PeriodsTest {

    private static final GameDay UTC = new GameDay(ZoneOffset.UTC, Clock.systemUTC());

    @Test
    void theWeekIsTheIsoWeekWithItsOwnYear() {
        assertThat(Periods.weekKey(LocalDate.parse("2026-12-28"))).isEqualTo("2026-W53");
        assertThat(Periods.weekKey(LocalDate.parse("2027-01-01"))).as("a Friday of the last week of 2026").isEqualTo("2026-W53");
        assertThat(Periods.weekKey(LocalDate.parse("2027-01-03"))).isEqualTo("2026-W53");
        assertThat(Periods.weekKey(LocalDate.parse("2027-01-04"))).isEqualTo("2027-W01");
        assertThat(Periods.weekKey(LocalDate.parse("2025-12-29"))).as("a Monday of 2025 in the first week of 2026").isEqualTo("2026-W01");
        assertThat(Periods.weekKey(LocalDate.parse("2027-03-01"))).isEqualTo("2027-W09");
    }

    @Test
    void aSeasonHas28DaysFromTheFirstDay() {
        Periods periods = new Periods(UTC, () -> "2026-12-21");
        assertThat(periods.seasonKey(LocalDate.parse("2026-12-20"))).isEmpty();
        assertThat(periods.seasonKey(LocalDate.parse("2026-12-21"))).contains("S1");
        assertThat(periods.seasonKey(LocalDate.parse("2027-01-17"))).as("day 27").contains("S1");
        assertThat(periods.seasonKey(LocalDate.parse("2027-01-18"))).as("day 28").contains("S2");
        assertThat(periods.seasonKey(LocalDate.parse("2027-12-19"))).as("day 363").contains("S13");
        assertThat(periods.seasonKey(LocalDate.parse("2027-12-20"))).as("day 364").contains("S14");
    }

    @Test
    void aBrokenFirstDayMeansNoSeasonButTheOtherPeriods() {
        Periods periods = new Periods(UTC, () -> "soon");
        assertThat(periods.keys(Instant.parse("2027-01-04T10:00:00Z"))).containsExactly("2027-01-04", "2027-W01", "all");
        assertThat(periods.key(Periods.SEASON, Instant.parse("2027-01-04T10:00:00Z"))).isEqualTo(Optional.empty());
    }

    @Test
    void theGameDayOfTheZoneDecidesEveryPeriod() {
        Periods tokyo = new Periods(new GameDay(ZoneId.of("Asia/Tokyo"), Clock.systemUTC()), () -> "2027-01-18");
        Instant sundayEvening = Instant.parse("2027-01-17T14:59:59.999Z"); // 23:59:59.999 in Tokyo
        Instant mondayStart = Instant.parse("2027-01-17T15:00:00Z"); // 00:00 of Monday in Tokyo
        assertThat(tokyo.keys(sundayEvening)).containsExactly("2027-01-17", "2027-W02", "all");
        assertThat(tokyo.keys(mondayStart)).containsExactly("2027-01-18", "2027-W03", "S1", "all");

        Periods newYork = new Periods(new GameDay(ZoneId.of("America/New_York"), Clock.systemUTC()), () -> "2026-12-21");
        assertThat(newYork.keys(Instant.parse("2027-01-01T03:00:00Z"))).as("still 31 December in New York")
                .containsExactly("2026-12-31", "2026-W53", "S1", "all");
    }
}
