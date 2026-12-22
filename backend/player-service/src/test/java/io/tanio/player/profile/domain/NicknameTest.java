package io.tanio.player.profile.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class NicknameTest {

    @Test
    void allowed() {
        for (String name : new String[] {"Al", "Tank_Hero_99", "탱크왕", "Tank왕2", "a234567890123456", "_x_"}) {
            assertThat(Nickname.problem(name)).as(name).isEmpty();
        }
    }

    @Test
    void refused() {
        for (String name : new String[] {"A", "a2345678901234567", "", "Tank Hero", "Tank#0042", "~12", "Tänk", "Tank!", "123", "__", "ㅋㅋㅋ"}) {
            assertThat(Nickname.problem(name)).as(name).isPresent();
        }
    }

    @Test
    void blockedWords() {
        BlockedWords words = new BlockedWords(Arrays.asList(word("admin", false), word("gm", true), word("병신", false)));
        assertThat(words.findIn("TheAdmin")).contains("admin");
        assertThat(words.findIn("Ad_Min7")).as("_ doesn't help").contains("admin");
        assertThat(words.findIn("GM")).contains("gm");
        assertThat(words.findIn("Dogma")).as("only the whole name").isEmpty();
        assertThat(words.findIn("너병신")).contains("병신");
        assertThat(words.findIn("TankHero")).isEmpty();
    }

    private static BlockedWord word(String word, boolean wholeName) {
        return new BlockedWord(word, wholeName, Instant.EPOCH);
    }
}
