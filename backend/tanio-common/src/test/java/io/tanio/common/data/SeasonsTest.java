package io.tanio.common.data;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** The seasons of ranking and the lobby (D47, D182): 28 game days from season.first-day, and the rules of the setting. */
class SeasonsTest {

    @Test
    void aSeasonIs28DaysFromTheFirstDayAndNothingBeforeIt() {
        Seasons seasons = new Seasons(() -> "2026-12-21");
        assertThat(seasons.number(LocalDate.parse("2026-12-20"))).isZero();
        assertThat(seasons.key(LocalDate.parse("2026-12-20"))).isEmpty();
        assertThat(seasons.number(LocalDate.parse("2026-12-21"))).isEqualTo(1);
        assertThat(seasons.key(LocalDate.parse("2027-01-17"))).contains("S1");
        assertThat(seasons.key(LocalDate.parse("2027-01-18"))).contains("S2");
        assertThat(seasons.number(LocalDate.parse("2027-12-20"))).as("13 × 28 = 364 days later").isEqualTo(14);
        assertThat(new Seasons(() -> "soon").number(LocalDate.parse("2027-01-18"))).as("not a date: no season").isZero();
        assertThat(seasons.firstDayOf(2)).contains(LocalDate.parse("2027-01-18"));
        assertThat(seasons.firstDayOf(0)).isEmpty();
        assertThat(new Seasons(() -> "soon").firstDayOf(1)).isEmpty();
    }

    @Test
    void theFirstDayIsAMonday() {
        assertThat(Seasons.problem("2027-01-04")).isNull();
        assertThat(Seasons.problem("2027-01-05")).contains("must be a Monday").contains("TUESDAY");
        assertThat(Seasons.problem("next week")).contains("a date like");
    }
}
