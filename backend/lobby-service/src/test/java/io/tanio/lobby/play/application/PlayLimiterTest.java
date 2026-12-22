package io.tanio.lobby.play.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

/** One /play per account in 2 s, and one at a time (D132). */
class PlayLimiterTest {

    private static final Instant T0 = Instant.parse("2026-12-22T12:00:00Z");
    private final PlayLimiter limiter = new PlayLimiter();

    @Test
    void aSlowCallBlocksTheNextUntilItIsFinished() {
        assertThat(limiter.tryCall(5, T0)).isTrue();
        assertThat(limiter.tryCall(5, T0.plusSeconds(1))).as("within 2 s").isFalse();
        assertThat(limiter.tryCall(5, T0.plusSeconds(5))).as("the first call still runs").isFalse();
        assertThat(limiter.tryCall(6, T0.plusSeconds(5))).as("another account").isTrue();

        limiter.finished(5);
        assertThat(limiter.tryCall(5, T0.plusSeconds(5))).isTrue();
        limiter.finished(5);
        assertThat(limiter.tryCall(5, T0.plusSeconds(6))).as("2 s since the last call that was let through").isFalse();
        assertThat(limiter.tryCall(5, T0.plusSeconds(7))).isTrue();
    }
}
