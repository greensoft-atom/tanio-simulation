package io.tanio.lobby.contest.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** The bracket of a tournament (guild-battles.md §5.3, D186): its size, the seed positions, the byes and the rounds' times. */
class BracketTest {

    private static final Instant START = Instant.parse("2027-01-08T18:00:00Z");

    @Test
    void theSizeIsTheNextPowerOfTwoAndTheSeedsMeetInTheUsualOrder() {
        assertThat(Arrays.asList(2, 3, 4, 5, 8, 9, 16, 17, 32).stream().map(Bracket::size).collect(Collectors.toList()))
                .containsExactly(2, 4, 4, 8, 8, 16, 16, 32, 32);
        assertThat(Bracket.seedOrder(4)).containsExactly(1, 4, 2, 3);
        assertThat(Bracket.seedOrder(8)).containsExactly(1, 8, 4, 5, 2, 7, 3, 6);
        assertThat(Bracket.seedOrder(16)).containsExactly(1, 16, 8, 9, 4, 13, 5, 12, 2, 15, 7, 10, 3, 14, 6, 11);
        assertThat(TournamentRules.rounds(8)).isEqualTo(3);
        assertThat(TournamentRules.rounds(32)).isEqualTo(5);
        assertThat(TournamentRules.plannedEnd(START, 8)).as("the final at 18:40, its 3 games 20 min apart")
                .isEqualTo(START.plus(Duration.ofMinutes(100)));
    }

    @Test
    void theTopSeedsGetTheByesAndTakeTheirSideInRoundTwo() {
        Instant now = START.minus(Duration.ofMinutes(5));
        List<ContestBracket> slots = Bracket.make(7, Arrays.asList(11L, 12L, 13L, 14L, 15L), START, now);
        assertThat(slots.stream().map(b -> b.getRound() + "." + b.getSlot() + " " + b.getGuildA() + " v " + b.getGuildB() + " "
                + b.getStatus() + " " + b.getWinnerGuildId() + " " + Duration.between(START, b.getStartsAt()).toMinutes())
                .collect(Collectors.toList())).containsExactly(
                        "1.0 11 v null DECIDED 11 0",
                        "1.1 14 v 15 WAITING null 0",
                        "1.2 12 v null DECIDED 12 0",
                        "1.3 13 v null DECIDED 13 0",
                        "2.0 11 v null WAITING null 20",
                        "2.1 12 v 13 WAITING null 20",
                        "3.0 null v null WAITING null 40");
        assertThat(slots.get(0).getDecidedAt()).isEqualTo(now);
        assertThat(slots.get(0).getContestId()).isEqualTo(7);

        List<ContestBracket> full = Bracket.make(7, Arrays.asList(1L, 2L, 3L, 4L), START, now);
        assertThat(full.stream().map(b -> b.getRound() + "." + b.getSlot() + " " + b.getGuildA() + " v " + b.getGuildB() + " "
                + b.getStatus()).collect(Collectors.toList())).containsExactly("1.0 1 v 4 WAITING", "1.1 2 v 3 WAITING",
                        "2.0 null v null WAITING");
    }
}
