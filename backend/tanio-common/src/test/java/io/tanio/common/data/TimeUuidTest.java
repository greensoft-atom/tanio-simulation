package io.tanio.common.data;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TimeUuidTest {

    private static final Instant NOW = Instant.parse("2026-12-21T10:00:00.123Z");

    @Test
    void isAValidUuidOfVersion7() {
        Set<UUID> ids = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            UUID id = TimeUuid.create(NOW);
            assertThat(id.version()).isEqualTo(7);
            assertThat(id.variant()).isEqualTo(2);
            assertThat(id.getMostSignificantBits() >>> 16).as("starts with the time").isEqualTo(NOW.toEpochMilli());
            ids.add(id);
        }
        assertThat(ids).hasSize(1_000);
    }

    @Test
    void laterIdsComeLater() {
        assertThat(TimeUuid.create(NOW.plusMillis(1)).toString()).isGreaterThan(TimeUuid.create(NOW).toString());
    }

    @Test
    void bytesAndBack() {
        UUID id = TimeUuid.create(NOW);
        assertThat(TimeUuid.toBytes(id)).hasSize(16);
        assertThat(TimeUuid.fromBytes(TimeUuid.toBytes(id))).isEqualTo(id);
    }
}
