package io.tanio.player.liveops.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Progress never passes the goal, and stops once the quest is completed (liveops.md §2.2). */
class PlayerQuestTest {

    private static final Instant NOW = Instant.parse("2027-01-04T12:00:00Z");

    @Test
    void progressStopsAtTheGoal() {
        PlayerQuest row = PlayerQuest.daily(1L, LocalDate.of(2027, 1, 4), 7L);
        assertThat(row.add(0, 10, NOW)).isFalse();
        assertThat(row.add(4, 10, NOW)).isTrue();
        assertThat(row.isCompleted()).isFalse();
        assertThat(row.add(9, 10, NOW)).isTrue();
        assertThat(row.getProgress()).isEqualTo(10);
        assertThat(row.getCompletedAt()).isEqualTo(NOW);
        assertThat(row.add(5, 10, NOW.plusSeconds(1))).as("completed").isFalse();
        assertThat(row.getCompletedAt()).isEqualTo(NOW);
        assertThat(row.ref()).isEqualTo("7:2027-01-04");
    }

    @Test
    void theHighestValueIsKept() {
        PlayerQuest row = PlayerQuest.overall(1L, 8L);
        assertThat(row.reach(20, 30, NOW)).isTrue();
        assertThat(row.reach(15, 30, NOW)).as("never lower").isFalse();
        assertThat(row.getProgress()).isEqualTo(20);
        assertThat(row.reach(31, 30, NOW)).isTrue();
        assertThat(row.getProgress()).isEqualTo(30);
        assertThat(row.isCompleted()).isTrue();
        assertThat(row.ref()).isEqualTo("8:-");
    }

    @Test
    void minutesAreCountedInSeconds() {
        assertThat(QuestObjective.PLAY_MINUTES.goal(30)).isEqualTo(1800);
        assertThat(QuestObjective.PLAY_MINUTES.shown(1799)).isEqualTo(29);
        assertThat(QuestObjective.KILL_PLAYERS.goal(30)).isEqualTo(30);
    }
}
