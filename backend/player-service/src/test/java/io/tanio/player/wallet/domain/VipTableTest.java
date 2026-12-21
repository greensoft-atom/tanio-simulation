package io.tanio.player.wallet.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.Test;

class VipTableTest {

    @Test
    void levelAt() {
        VipTable table = new VipTable(Arrays.asList(rule(2, 10_000), rule(0, 0), rule(1, 2_000)));
        assertThat(table.levelAt(0)).isZero();
        assertThat(table.levelAt(1_999)).isZero();
        assertThat(table.levelAt(2_000)).isEqualTo(1);
        assertThat(table.levelAt(1_000_000)).isEqualTo(2);
    }

    @Test
    void refusesBrokenTables() {
        assertThatThrownBy(() -> new VipTable(Collections.emptyList())).hasMessageContaining("level 0");
        assertThatThrownBy(() -> new VipTable(Arrays.asList(rule(0, 0), rule(2, 10)))).hasMessageContaining("level 1 is missing");
        assertThatThrownBy(() -> new VipTable(Arrays.asList(rule(0, 0), rule(1, 0)))).hasMessageContaining("more points");
    }

    private static VipRule rule(int level, long points) {
        return new VipRule(level, points, 0, 0, 0, null);
    }
}
