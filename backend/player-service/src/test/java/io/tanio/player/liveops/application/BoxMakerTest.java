package io.tanio.player.liveops.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** The 7 days of the birthday gift (D159). */
class BoxMakerTest {

    @Test
    void theBirthdayAndTheSixDaysAfterIt() {
        assertThat(BoxMaker.birthdayFor(5, 10, LocalDate.of(2027, 5, 9))).isNull();
        assertThat(BoxMaker.birthdayFor(5, 10, LocalDate.of(2027, 5, 10))).isEqualTo(LocalDate.of(2027, 5, 10));
        assertThat(BoxMaker.birthdayFor(5, 10, LocalDate.of(2027, 5, 16))).isEqualTo(LocalDate.of(2027, 5, 10));
        assertThat(BoxMaker.birthdayFor(5, 10, LocalDate.of(2027, 5, 17))).isNull();
    }

    @Test
    void aBirthdayAtTheEndOfTheYearIsStillLastYearsInJanuary() {
        assertThat(BoxMaker.birthdayFor(12, 28, LocalDate.of(2028, 1, 2))).as("ref = 2027").isEqualTo(LocalDate.of(2027, 12, 28));
        assertThat(BoxMaker.birthdayFor(12, 28, LocalDate.of(2028, 1, 4))).isNull();
    }

    @Test
    void the29thOfFebruaryIsThe28thInOtherYears() {
        assertThat(BoxMaker.birthdayFor(2, 29, LocalDate.of(2027, 2, 28))).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(BoxMaker.birthdayFor(2, 29, LocalDate.of(2028, 2, 28))).isNull();
        assertThat(BoxMaker.birthdayFor(2, 29, LocalDate.of(2028, 2, 29))).isEqualTo(LocalDate.of(2028, 2, 29));
    }
}
