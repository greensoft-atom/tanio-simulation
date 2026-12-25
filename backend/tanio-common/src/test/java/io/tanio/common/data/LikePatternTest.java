package io.tanio.common.data;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The signs of LIKE are normal characters in a search (escape '!'). */
class LikePatternTest {

    @Test
    void percentUnderscoreAndTheEscapeSignAreEscaped() {
        assertThat(LikePattern.startingWith("u%r")).isEqualTo("u!%r%");
        assertThat(LikePattern.startingWith(" user_ ")).isEqualTo("user!_%");
        assertThat(LikePattern.startingWith("a!b")).isEqualTo("a!!b%");
        assertThat(LikePattern.startingWith(null)).isEqualTo("%");
        assertThat(LikePattern.exactly("100%_!")).isEqualTo("100!%!_!!");
    }
}
