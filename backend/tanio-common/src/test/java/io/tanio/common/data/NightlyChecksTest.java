package io.tanio.common.data;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class NightlyChecksTest {

    @Test
    void allRight() {
        assertThat(new NightlyChecks(Arrays.asList(check("a", Collections::emptyList), check("b", Collections::emptyList)), null).checkAll())
                .isEqualTo("OK: 2 checks");
    }

    @Test
    void oneCheckDoesNotStopTheOthers() {
        NightlyCheck broken = check("broken", () -> {
            throw new IllegalStateException("no database");
        });
        NightlyCheck wrong = check("wallets", () -> Arrays.asList("player 1", "player 2"));
        assertThat(new NightlyChecks(Arrays.asList(broken, wrong, check("fine", Collections::emptyList)), null).checkAll())
                .isEqualTo("FAILED: broken didn't run, wallets 2. Details in the log");
    }

    private static NightlyCheck check(String name, Supplier<List<String>> problems) {
        return new NightlyCheck() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public List<String> problems() {
                return problems.get();
            }
        };
    }
}
