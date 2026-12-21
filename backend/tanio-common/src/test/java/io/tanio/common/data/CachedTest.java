package io.tanio.common.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class CachedTest {

    private Instant now = Instant.parse("2026-12-21T10:00:00Z");
    private int reads;
    private Supplier<String> table = () -> "old";
    private final Cached<String> cached = new Cached<>("test_table", new TestClock(), () -> {
        reads++;
        return table.get();
    });

    @Test
    void readsAtTheStartAndAgainAfter60Seconds() {
        assertThat(reads).isEqualTo(1);
        assertThat(cached.get()).isEqualTo("old");
        table = () -> "new";
        now = now.plusSeconds(59);
        assertThat(cached.get()).isEqualTo("old");
        now = now.plusSeconds(1);
        assertThat(cached.get()).isEqualTo("new");
        assertThat(reads).isEqualTo(2);
    }

    @Test
    void keepsTheOldValuesIfTheNewOnesAreBroken() {
        table = () -> {
            throw new IllegalStateException("level 42 is missing");
        };
        now = now.plus(Duration.ofMinutes(2));
        assertThat(cached.get()).isEqualTo("old");
        assertThat(cached.get()).isEqualTo("old");
        assertThat(reads).as("a broken table is read once per minute, not at every request").isEqualTo(2);
        table = () -> "repaired";
        now = now.plus(Duration.ofMinutes(1));
        assertThat(cached.get()).isEqualTo("repaired");
    }

    @Test
    void withABrokenTableTheServiceDoesNotStart() {
        table = () -> {
            throw new IllegalStateException("the table is empty");
        };
        assertThatThrownBy(() -> new Cached<>("test_table", new TestClock(), () -> table.get())).hasMessage("the table is empty");
    }

    @Test
    void readsAgainAtOnceIfToldSo() {
        table = () -> "new";
        cached.readAgain();
        assertThat(cached.get()).isEqualTo("new");
    }

    private final class TestClock extends Clock {

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
