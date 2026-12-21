package io.tanio.common.gamedata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Collections;
import org.junit.jupiter.api.Test;

class RewardTest {

    @Test
    void everyPartMayBeMissing() throws Exception {
        assertThat(read("{'blue': 30, 'red': 5, 'exp': 100, 'items': [{'code': 'MINE', 'qty': 2}]}"))
                .isEqualTo(new Reward(30, 5, 100, Collections.singletonList(new Reward.Item("MINE", 2))));
        assertThat(read("{'exp': 100}")).isEqualTo(new Reward(0, 0, 100, Collections.emptyList()));
        assertThat(read("{}")).isEqualTo(Reward.NOTHING);
        assertThat(Reward.read(null)).isEqualTo(Reward.NOTHING);
    }

    @Test
    void typingMistakesAreRefused() {
        for (String wrong : new String[] {"{'bleu': 30}", "{'blue': '30'}", "{'blue': -30}", "{'blue': 0}", "{'blue': 1.5}", "{'blue': 9999999999}",
                "[]", "30", "{'items': [{'code': 'MINE'}]}", "{'items': [{'qty': 1}]}", "{'items': [{'code': 'MINE', 'quantity': 1}]}",
                "{'items': [{'code': 'MINE', 'qty': 0}]}", "{'items': ['MINE']}"}) {
            assertThatThrownBy(() -> read(wrong)).as(wrong).isInstanceOf(IllegalStateException.class).hasMessageStartingWith("Reward ");
        }
    }

    private static Reward read(String json) throws Exception {
        return Reward.read(new ObjectMapper().readTree(json.replace('\'', '"')));
    }
}
