package io.tanio.warmup;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Makes surefire resolve its JUnit 5 provider during env/m2-fill.sh. */
class WarmupTest {
    @Test
    void runsOnJava8() {
        assertThat(System.getProperty("java.specification.version")).isEqualTo("1.8");
    }
}
