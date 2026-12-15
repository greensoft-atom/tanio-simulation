package io.tanio.identity.account.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AccountTest {

    private static final Duration WINDOW = Duration.ofMinutes(15);
    private final Instant start = Instant.parse("2026-12-15T10:00:00Z");
    private final Account account = Account.register("tank_hero", "hash", start);

    @Test
    void tenWrongPasswordsLockTheLoginFor15Minutes() {
        fail(9, start);
        assertThat(account.isLocked(start)).isFalse();
        fail(1, start.plusSeconds(60));
        assertThat(account.isLocked(start.plusSeconds(61))).isTrue();
        assertThat(account.isLocked(start.plusSeconds(60).plus(WINDOW))).isFalse();
    }

    @Test
    void oldWrongPasswordsDontCount() {
        fail(9, start);
        fail(9, start.plus(WINDOW));
        assertThat(account.isLocked(start.plus(WINDOW))).isFalse();
    }

    @Test
    void aGoodLoginClearsTheCounter() {
        fail(9, start);
        account.loginSucceeded(start);
        fail(9, start);
        assertThat(account.isLocked(start)).isFalse();
    }

    private void fail(int times, Instant when) {
        for (int i = 0; i < times; i++) {
            account.loginFailed(when, 10, WINDOW);
        }
    }
}
