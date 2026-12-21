package io.tanio.common.gamedata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class TankClassesTest {

    @Test
    void theTreeOfTheGame() {
        TankClasses tree = TankClasses.load();
        assertThat(tree.all()).hasSize(31);
        for (int tier = 0; tier < 4; tier++) {
            int wanted = tier;
            assertThat(tree.all().stream().filter(c -> c.getTier() == wanted)).as("tier " + tier).hasSize(new int[] {1, 4, 10, 16}[tier]);
        }
        assertThat(tree.find("HexaCanon").get().getParent()).as("the client has a typing mistake here").isEqualTo("DoubleFlankCanon");
        assertThat(tree.find("NoSuchClass")).isEmpty();
    }

    @Test
    void aBrokenTreeIsRefused() {
        TankClass simple = new TankClass("A", "A", 0, null);
        assertThatThrownBy(() -> new TankClasses(Arrays.asList(simple, new TankClass("B", "B", 1, "X")))).hasMessageContaining("wrong parent");
        assertThatThrownBy(() -> new TankClasses(Arrays.asList(simple, new TankClass("B", "B", 2, "A")))).hasMessageContaining("wrong parent");
        assertThatThrownBy(() -> new TankClasses(Arrays.asList(simple, simple))).hasMessageContaining("twice");
    }
}
