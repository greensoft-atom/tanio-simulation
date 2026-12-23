package io.tanio.gameserver.match;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.result.MatchEnd;
import io.tanio.game.result.MatchPart;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The phases and the books of a match (game-modes.md §8, D163, D171), with small numbers: 60 s, 15 s, 2 humans, 20 s, 10 s. */
class MatchTest {

    private static final int T = Protocol.TICK_RATE;
    private static final Instant START = Instant.parse("2026-12-23T10:00:00Z");
    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final Match match = new Match(new ModeRules.Match(60, 15, 2, 20, 10, 0), 2);

    @Test
    void itWaitsRunsAndRestsAndCountsTheSeconds() {
        assertThat(match.phase()).isEqualTo(Match.Phase.WAITING);
        assertThat(match.secondsLeft(5)).isZero();
        assertThat(match.matchId()).isNull();
        assertThat(match.enoughHumans(new int[] {0, 2, 1})).isFalse();
        assertThat(match.enoughHumans(new int[] {0, 2, 2})).isTrue();

        match.start(100, START, ID);
        assertThat(match.isRunning()).isTrue();
        assertThat(match.matchId()).isEqualTo(ID);
        assertThat(match.secondsLeft(100)).isEqualTo(60);
        run(100, 1, 2, 2);
        assertThat(match.secondsLeft(101)).as("59.95 s: rounded up").isEqualTo(60);
        run(101, 60 * T - 1, 2, 2);
        assertThat(match.timeIsUp()).isTrue();
        assertThat(match.secondsLeft(100 + 60 * T)).isZero();

        match.end(1300, 2);
        assertThat(match.phase()).isEqualTo(Match.Phase.INTERMISSION);
        assertThat(match.lastWinner()).isEqualTo(2);
        assertThat(match.secondsLeft(1300)).isEqualTo(15);
        assertThat(match.intermissionIsOver(1300 + 15 * T - 1)).isFalse();
        assertThat(match.intermissionIsOver(1300 + 15 * T)).isTrue();
        match.waitForPlayers(1600);
        assertThat(match.phase()).isEqualTo(Match.Phase.WAITING);
        assertThat(match.lastWinner()).as("shown until the next match ends").isEqualTo(2);
    }

    @Test
    void inTagTheBooksKeepTheFirstTeamAndTheRoomAsAWholeNeedsTheHumans() {
        Match tag = new Match(new ModeRules.Match(60, 15, 2, 20, 10, 0), 2, true);
        assertThat(tag.enoughHumans(new int[] {0, 3, 1})).as("2 × 2 humans on any team").isTrue();
        assertThat(tag.enoughHumans(new int[] {0, 3, 0})).isFalse();
        tag.start(0, START, ID);
        for (int t = 0; t < 30 * T; t++) {
            tag.tick(t, new int[] {0, 3, 1});
            tag.active(7, 2);
        }
        tag.lifeEnded(7, 2, 1, 100); // killed by Blue: on Blue from now on
        for (int t = 30 * T; t < 40 * T; t++) {
            tag.tick(t, new int[] {0, 3, 0});
            tag.active(7, 1);
        }
        tag.lifeEnded(7, 1, 2, 50);
        assertThat(tag.played(7, 1)).isTrue();
        assertThat(tag.counted()).as("4 humans for 30 of 40 s").isTrue();
        MatchPart part = tag.partOf(7, 1, START.plusSeconds(40), MatchEnd.GOAL, 1, true, 4);
        assertThat(part.getTeam()).as("its first team").isEqualTo(2);
        assertThat(part.getWon()).as("a tagged player doesn't win with its new team").isFalse();
        assertThat(part.getKills()).isEqualTo(3);
        assertThat(part.getScore()).isEqualTo(150);
        assertThat(part.getSeconds()).as("active on both teams").isEqualTo(40);
        assertThat(part.getQualified()).isTrue();
        for (int t = 40 * T; t < 90 * T; t++) {
            tag.tick(t, new int[] {0, 3, 0});
        }
        assertThat(tag.counted()).as("then 3 humans for 50 s: less than half").isFalse();
    }

    @Test
    void aGuildMatchWarmsUpThenRunsWithTheSameIdAndATieGoesIntoOvertime() {
        Match guild = new Match(new ModeRules.Match(60, 15, 1, 20, 10, 30), 2, 30, 77L, true);
        guild.warmUp(0, START, ID);
        assertThat(guild.phase()).isEqualTo(Match.Phase.WARMUP);
        assertThat(guild.isOn() && !guild.isRunning()).as("no goal, no books yet; a stop ends it").isTrue();
        assertThat(guild.secondsLeft(0)).isEqualTo(30);
        assertThat(guild.warmUpIsOver(30 * T - 1)).isFalse();
        assertThat(guild.warmUpIsOver(30 * T)).isTrue();

        guild.play(30 * T);
        assertThat(guild.isRunning()).isTrue();
        assertThat(guild.matchId()).isEqualTo(ID);
        assertThat(guild.secondsLeft(30 * T)).isEqualTo(60);
        guild.lifeEnded(1, 1, 2, 100);
        run(guild, 30 * T, 60 * T, 1, 1);
        assertThat(guild.timeIsUp()).isTrue();
        assertThat(guild.goesOnInOvertime(90 * T)).isTrue();
        assertThat(guild.phase()).isEqualTo(Match.Phase.OVERTIME);
        assertThat(guild.isRunning()).isTrue();
        assertThat(guild.secondsLeft(90 * T)).isEqualTo(30);
        run(guild, 90 * T, 30 * T - 1, 1, 1);
        assertThat(guild.goesOnInOvertime(120 * T - 1)).isTrue();
        run(guild, 120 * T - 1, 1, 1, 1);
        assertThat(guild.goesOnInOvertime(120 * T)).as("over: a draw").isFalse();

        MatchPart part = guild.partOf(1, 1, START.plusSeconds(120), MatchEnd.TIME, 0, true, 2);
        assertThat(part.getGuildMatchId()).isEqualTo(77L);
        assertThat(part.getStartedAt()).as("the start of the warm-up").isEqualTo(START);
        assertThat(part.getKills()).isEqualTo(2);
        assertThat(part.problem()).isNull();
        assertThat(match.goesOnInOvertime(0)).as("no overtime in the rules").isFalse();
    }

    @Test
    void aMatchCountsWhenEveryTeamHadEnoughHumansForHalfOfIt() {
        match.start(0, START, ID);
        assertThat(match.counted()).as("not a tick yet").isFalse();
        run(0, 10 * T, 2, 2);
        run(10 * T, 10 * T, 2, 1);
        assertThat(match.counted()).as("Red had 2 for half of the time").isTrue();
        run(20 * T, 1, 2, 1);
        assertThat(match.counted()).as("just below half").isFalse();
    }

    @Test
    void aTeamWithoutAConnectedHumanForTheForfeitTimeGivesUp() {
        match.start(0, START, ID);
        run(0, 5 * T, 2, 2);
        assertThat(match.forfeitWinner(5 * T)).isEqualTo(-1);
        run(5 * T, 10 * T - 1, 1, 0);
        assertThat(match.forfeitWinner(15 * T - 2)).as("Red's last human was in tick %s", 5 * T - 1).isEqualTo(-1);
        assertThat(match.forfeitWinner(15 * T - 1)).as("10 s without a human: Blue wins").isEqualTo(1);
        assertThat(match.forfeitWinner(30 * T)).as("nobody for 10 s: a draw").isEqualTo(0);
    }

    @Test
    void theEmptyTeamOfAClashOfThreeGuildsGivesUpFirstAndATeamThatGaveUpStaysOut() {
        Match clash = new Match(new ModeRules.Match(60, 15, 1, 20, 10, 0), 4, 30, 90L, true);
        clash.warmUp(0, START, ID);
        clash.play(30 * T);
        for (long tick = 30 * T; tick < 45 * T; tick++) {
            clash.tick(tick, new int[] {0, 1, 1, 1, 0}); // Purple has no side
        }
        assertThat(clash.forfeitWinner(45 * T)).as("Purple gave up, three sides play on").isEqualTo(-1);
        assertThat(clash.isOut(4) && !clash.isOut(3)).isTrue();
        for (long tick = 45 * T; tick < 55 * T; tick++) {
            clash.tick(tick, new int[] {0, 0, 0, 1, 1}); // a Purple player comes late
        }
        assertThat(clash.forfeitWinner(55 * T)).as("Green is the last side left: Purple stays out").isEqualTo(3);
        assertThat(clash.isOut(1) && clash.isOut(4)).isTrue();
        clash.play(60 * T);
        assertThat(clash.isOut(4)).as("a new match").isFalse();
    }

    @Test
    void thePartOfAFinalLife() {
        match.start(0, START, ID);
        run(0, 30 * T, 2, 2);
        for (int i = 0; i < 20 * T; i++) {
            match.active(7, 1);
        }
        for (int i = 0; i < 20 * T - 1; i++) {
            match.active(8, 2);
        }
        match.lifeEnded(7, 1, 2, 300);
        match.lifeEnded(7, 1, 1, 200);
        Instant end = START.plusSeconds(30);

        MatchPart blue = match.partOf(7, 1, end, MatchEnd.TIME, 1, match.counted(), 2);
        assertThat(blue.getMatchId()).isEqualTo(ID);
        assertThat(blue.getStartedAt()).isEqualTo(START);
        assertThat(blue.getEndedAt()).isEqualTo(end);
        assertThat(blue.getEndReason()).isEqualTo("TIME");
        assertThat(blue.getCounted()).isTrue();
        assertThat(blue.getKills()).as("over all lives").isEqualTo(3);
        assertThat(blue.getScore()).isEqualTo(500);
        assertThat(blue.getSeconds()).isEqualTo(20);
        assertThat(blue.getQualified()).as("20 s active").isTrue();
        assertThat(blue.getWon()).isTrue();
        assertThat(blue.problem()).isNull();

        MatchPart red = match.partOf(8, 2, end, MatchEnd.TIME, 1, true, 2);
        assertThat(red.getQualified()).as("one tick short").isFalse();
        assertThat(red.getWon()).isFalse();
        assertThat(red.problem()).isNull();

        MatchPart nobody = match.partOf(9, 2, end, MatchEnd.TIME, 0, true, 2);
        assertThat(nobody.getKills()).isZero();
        assertThat(nobody.getSeconds()).isZero();
        assertThat(nobody.getWon()).as("a draw: neither won nor lost").isNull();
        assertThat(nobody.problem()).isNull();

        MatchPart drained = match.partOf(7, 1, end, MatchEnd.DRAIN, 0, false, 2);
        assertThat(drained.getQualified()).as("a match that doesn't count qualifies nobody").isFalse();
        assertThat(drained.problem()).isNull();
    }

    @Test
    void anAccountThatComesBackOnTheOtherTeamStartsAgain() {
        match.start(0, START, ID);
        run(0, 30 * T, 2, 2);
        for (int i = 0; i < 25 * T; i++) {
            match.active(7, 1);
        }
        match.lifeEnded(7, 1, 4, 900);
        assertThat(match.partOf(7, 2, START.plusSeconds(30), MatchEnd.GOAL, 2, true, 2).getQualified())
                .as("the time on Blue doesn't qualify it for Red's win").isFalse();
        match.active(7, 2);
        match.lifeEnded(7, 2, 1, 100);

        MatchPart red = match.partOf(7, 2, START.plusSeconds(30), MatchEnd.GOAL, 2, true, 2);
        assertThat(red.getKills()).as("only the lives for Red").isEqualTo(1);
        assertThat(red.getScore()).isEqualTo(100);
        assertThat(red.getSeconds()).isZero();
        assertThat(red.getQualified()).isFalse();
        assertThat(red.getWon()).isTrue();
    }

    @Test
    void aNewMatchStartsAFreshBook() {
        match.start(0, START, ID);
        run(0, 5 * T, 2, 2);
        match.active(7, 1);
        match.lifeEnded(7, 1, 4, 900);
        match.end(5 * T, 0);
        UUID next = UUID.fromString("00000000-0000-0000-0000-000000000002");
        match.start(20 * T, START.plusSeconds(20), next);
        assertThat(match.secondsLeft(20 * T)).isEqualTo(60);
        MatchPart part = match.partOf(7, 1, START.plusSeconds(21), MatchEnd.GOAL, 1, false, 2);
        assertThat(part.getMatchId()).isEqualTo(next);
        assertThat(part.getKills()).isZero();
        assertThat(part.getScore()).isZero();
        assertThat(part.getSeconds()).isZero();
        assertThat(match.forfeitWinner(20 * T + 10 * T - 1)).as("the forfeit clock starts with the match").isEqualTo(-1);
    }

    /** `count` ticks from `first` with these connected humans per team. */
    private void run(long first, int count, int blue, int red) {
        run(match, first, count, blue, red);
    }

    private static void run(Match match, long first, int count, int blue, int red) {
        for (int i = 0; i < count; i++) {
            match.tick(first + i, new int[] {0, blue, red});
        }
    }
}
