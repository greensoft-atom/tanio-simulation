package io.tanio.player.profile.domain;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.common.events.AccountStatus;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PlayerTest {

    private static final Instant NOW = Instant.parse("2026-12-21T12:00:00Z");

    @Test
    void theNewestStatusCounts() {
        Player player = Player.create(1L, "Tank48213", 42, NOW);
        assertThat(player.tagText()).isEqualTo("0042");
        assertThat(player.changeStatus(AccountStatus.BANNED, NOW, NOW)).isTrue();
        assertThat(player.changeStatus(AccountStatus.ACTIVE, NOW.plusSeconds(9), NOW)).isTrue();
        assertThat(player.changeStatus(AccountStatus.BANNED, NOW, NOW)).as("older").isFalse();
        assertThat(player.isActive()).isTrue();
    }

    @Test
    void aVipLevelIsNeverLost() {
        Player player = Player.create(1L, "Tank48213", 42, NOW);
        player.addVipPoints(2_000, 1, NOW);
        player.addVipPoints(10, 0, NOW); // the rules became harder in the meantime
        assertThat(player.getVipLevel()).isEqualTo(1);
        assertThat(player.getVipPoints()).isEqualTo(2_010);
        assertThat(player.getProfileVersion()).isEqualTo(2);
    }
}
