package io.tanio.identity.account.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ClientVersionTest {

    @Test
    void numberByNumber() {
        assertThat(older("1.0.9", "1.0.10")).isTrue();
        assertThat(older("1.0.10", "1.0.9")).isFalse();
        assertThat(older("0.9.99", "1.0.0")).isTrue();
        assertThat(older("2.0.0", "1.9.9")).isFalse();
        assertThat(older("1.0.0", "1.0.0")).as("the same is not older").isFalse();
    }

    @Test
    void missingNumbersAndLetters() {
        assertThat(ClientVersion.of("1.2").compareTo(ClientVersion.of("1.2.0"))).isZero();
        assertThat(ClientVersion.of("1.2.0-beta").compareTo(ClientVersion.of("1.2.0"))).isZero();
        assertThat(older("1.1.9-rc2", "1.2.0")).isTrue();
        assertThat(older("abc", "0.0.1")).as("no number = 0").isTrue();
        assertThat(older("", "0.0.0")).isFalse();
    }

    private static boolean older(String a, String b) {
        return ClientVersion.of(a).isOlderThan(ClientVersion.of(b));
    }
}
