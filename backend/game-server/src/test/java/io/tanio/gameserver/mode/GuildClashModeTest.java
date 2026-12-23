package io.tanio.gameserver.mode;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.gameserver.sim.SimKit;
import io.tanio.gameserver.world.Tank;
import org.junit.jupiter.api.Test;

/** The points, the goal and the places of Guild Clash (game-modes.md §12, D178), on a map without shapes. */
class GuildClashModeTest {

    private static final int BLUE = Codes.TEAM_BLUE;
    private static final int RED = Codes.TEAM_RED;
    private static final int GREEN = Codes.TEAM_GREEN;
    private static final int PURPLE = Codes.TEAM_PURPLE;
    private static final int T = Protocol.TICK_RATE;

    /** 2 points a kill, a point a second of holding, the first to 10 */
    private final SimKit kit = new SimKit(7L, SimKit.clashOf(2, 1, 10));
    private final GuildClashMode mode = (GuildClashMode) kit.sim.mode();
    private final Tank centre = centre();

    @Test
    void theRealRulesHaveOneNeutralDominatorInTheCentreThatIsAnEnemyOfEverySide() {
        SimKit real = new SimKit(7L, SimKit.teamsWithThings(Mode.GUILD_CLASH, 0, 0));
        GuildClashMode clash = (GuildClashMode) real.sim.mode();
        ModeRules rules = SimKit.DATA.mode(Mode.GUILD_CLASH);
        assertThat(clash.dominators()).hasSize(1);
        RoomMessages.DominatorState state = clash.dominators().get(0);
        Tank c = real.world.tank(state.getTankId());
        assertThat(c.dominator && c.x == 0 && c.z == 0).isTrue();
        assertThat(state.getTeam()).isEqualTo(Codes.TEAM_NONE);
        assertThat(clash.goal()).isEqualTo(rules.getClash().getGoal());

        Tank blue = real.teamTank(20, BLUE, 100, 0);
        Tank blueToo = real.teamTank(21, BLUE, 100, 20);
        Tank purple = real.teamTank(22, PURPLE, -100, 0);
        assertThat(clash.enemies(blue.id, blueToo.id)).isFalse();
        assertThat(clash.enemies(blue.id, purple.id)).isTrue();
        assertThat(clash.enemies(c.id, blue.id) && clash.enemies(c.id, purple.id)).isTrue();
        c.team = BLUE;
        assertThat(clash.enemies(c.id, blue.id)).as("the side that holds it").isFalse();
        assertThat(clash.enemies(c.id, purple.id)).isTrue();
    }

    @Test
    void aKillOfATankOfAnotherSideGivesPointsOnlyWhileTheMatchRuns() {
        mode.matchStarted();
        Tank blue = kit.teamTank(20, BLUE, 100, 0);
        Tank red = kit.teamTank(21, RED, 100 + blue.radius * 2 - 0.1, 0);
        kit.unprotect(blue, red);
        kit.wound(red, 0.1);
        kit.ticks(1);
        assertThat(red.alive).isFalse();
        assertThat(mode.score(BLUE)).as("the warm-up").isZero();

        mode.setRunning(true);
        Tank green = kit.teamTank(22, GREEN, -100, 0);
        Tank purple = kit.teamTank(23, PURPLE, -100 + green.radius * 2 - 0.1, 0);
        kit.unprotect(green, purple);
        kit.wound(purple, 0.1);
        kit.ticks(1);
        assertThat(purple.alive).isFalse();
        assertThat(mode.score(GREEN)).isEqualTo(2);
        assertThat(mode.score(PURPLE) + mode.score(BLUE) + mode.score(RED)).isZero();
    }

    @Test
    void theCentreKillsForTheSideThatHoldsIt() {
        mode.matchStarted();
        mode.setRunning(true);
        centre.team = RED;
        Tank blue = kit.teamTank(20, BLUE, 100, 0);
        kit.place(blue, centre.x + centre.radius + blue.radius - 0.1, centre.z);
        kit.unprotect(blue);
        kit.wound(blue, 0.1);
        kit.ticks(1);
        assertThat(blue.alive).isFalse();
        assertThat(mode.score(RED)).as("2 for the kill, no second of holding yet").isEqualTo(2);
    }

    @Test
    void holdingTheCentreGivesAPointASecondAndTheSecondsAddUpOverTheMatch() {
        mode.matchStarted();
        mode.setRunning(true);
        centre.team = BLUE;
        kit.ticks(T - 1);
        assertThat(mode.score(BLUE)).isZero();
        kit.ticks(1);
        assertThat(mode.score(BLUE)).isEqualTo(1);
        kit.ticks(T / 2);
        centre.team = RED;
        kit.ticks(T);
        assertThat(mode.score(RED)).isEqualTo(1);
        centre.team = BLUE;
        kit.ticks(T / 2);
        assertThat(mode.score(BLUE)).as("half a second before Red took it, half after").isEqualTo(2);
        centre.team = Codes.TEAM_NONE;
        kit.ticks(3 * T);
        assertThat(mode.score(BLUE) + mode.score(RED)).as("neutral").isEqualTo(3);

        mode.setRunning(false);
        centre.team = BLUE;
        kit.ticks(3 * T);
        assertThat(mode.score(BLUE)).as("after the end").isEqualTo(2);
        mode.matchStarted();
        assertThat(mode.score(BLUE)).isZero();
        assertThat(mode.dominators().get(0).getTeam()).as("a new match: neutral again").isEqualTo(Codes.TEAM_NONE);
    }

    @Test
    void theFirstSideToTheGoalWinsAtTheTimeLimitTheMostPointsWinAndATieIsADraw() {
        mode.matchStarted();
        mode.setRunning(true);
        centre.team = GREEN;
        kit.ticks(9 * T);
        assertThat(mode.winnerAtTime()).isEqualTo(GREEN);
        centre.team = PURPLE;
        kit.ticks(9 * T);
        assertThat(mode.score(PURPLE)).isEqualTo(9);
        assertThat(mode.winnerAtTime()).as("9 each").isZero();
        assertThat(mode.winnerNow()).isZero();
        kit.ticks(T);
        assertThat(mode.winnerNow()).isEqualTo(PURPLE);
        assertThat(mode.winnerAtTime()).isEqualTo(PURPLE);
    }

    @Test
    void theWinnerIsFirstAndSidesWithAsManyPointsShareAPlace() {
        mode.matchStarted();
        mode.setRunning(true);
        hold(BLUE, 4);
        hold(RED, 4);
        hold(GREEN, 2);
        assertThat(mode.winnerAtTime()).as("Blue and Red 4 each").isZero();
        assertThat(places(0)).as("a draw: Purple, with none, after the 3 others").containsExactly(1, 1, 3, 4);
        assertThat(places(GREEN)).as("Green won by forfeit").containsExactly(2, 2, 1, 4);
        assertThat(places(PURPLE)).containsExactly(2, 2, 4, 1);
        hold(RED, 1);
        assertThat(mode.winnerAtTime()).isEqualTo(RED);
        assertThat(places(RED)).containsExactly(2, 1, 3, 4);
        assertThat(mode.place(Codes.TEAM_NONE, RED)).isZero();

        mode.matchStarted();
        assertThat(places(0)).as("nobody has a point: every side shares the first place").containsExactly(1, 1, 1, 1);
    }

    @Test
    void aSideThatIsOutKeepsItsPointsButGetsNoMoreLosesTheCentreCantWinAndComesAfterTheSidesStillIn() {
        mode.matchStarted();
        mode.setRunning(true);
        hold(BLUE, 5);
        hold(RED, 2);
        centre.team = BLUE;
        mode.sideOut(BLUE);
        assertThat(centre.team).as("neutral again").isEqualTo(Codes.TEAM_NONE);
        assertThat(centre.health).isEqualTo(centre.maxHealth);
        centre.team = BLUE; // as if a mine of Blue had given it back
        mode.sideOut(BLUE); // the room tells it in every tick
        kit.ticks(3 * T);
        assertThat(centre.team).isEqualTo(Codes.TEAM_NONE);
        Tank blue = kit.teamTank(20, BLUE, 100, 0);
        Tank green = kit.teamTank(21, GREEN, 100 + blue.radius * 2 - 0.1, 0);
        kit.unprotect(blue, green);
        kit.wound(green, 0.1);
        kit.ticks(1);
        assertThat(green.alive).isFalse();
        assertThat(mode.score(BLUE)).as("no points for the kill").isEqualTo(5);

        assertThat(mode.winnerAtTime()).as("Blue has the most, but it is out").isEqualTo(RED);
        assertThat(places(RED)).as("Blue after Green and Purple, which have none").containsExactly(4, 1, 2, 2);
        mode.sideOut(GREEN);
        assertThat(places(RED)).as("both out: more points first").containsExactly(3, 1, 4, 2);
        hold(PURPLE, 2);
        assertThat(mode.winnerAtTime()).as("Red and Purple 2 each").isZero();
        assertThat(places(0)).containsExactly(3, 1, 4, 1);
    }

    @Test
    void twoSidesAtTheGoalInOneTickWithAsManyPointsPlayOnWithMoreTheOneWithMoreWins() {
        mode.matchStarted();
        mode.setRunning(true);
        hold(BLUE, 8);
        hold(RED, 8);
        killsInOneTick(20, 100);
        assertThat(mode.score(BLUE)).isEqualTo(10);
        assertThat(mode.score(RED)).isEqualTo(10);
        assertThat(mode.winnerNow()).as("10 each").isZero();
        hold(BLUE, 1);
        assertThat(mode.winnerNow()).isEqualTo(BLUE);

        mode.matchStarted();
        hold(BLUE, 9);
        hold(RED, 8);
        killsInOneTick(30, 160);
        assertThat(mode.winnerNow()).as("11 and 10").isEqualTo(BLUE);
    }

    @Test
    void aMineKillGivesPointsABaseKillDoesnt() {
        mode.matchStarted();
        mode.setRunning(true);
        Tank layer = kit.teamTank(20, GREEN, -100, 100);
        Tank red = kit.teamTank(21, RED, 100, 0);
        long tick = kit.world.tick;
        kit.world.mines.add(layer, red.x + red.radius + 0.5, red.z, tick, tick + 60L * T);
        kit.wound(red, 0.1);
        kit.ticks(1);
        assertThat(red.alive).isFalse();
        assertThat(mode.score(GREEN)).isEqualTo(2);

        ModeRules.Base blueBase = kit.world.rules.getTeams().base(BLUE);
        Tank purple = kit.teamTank(22, PURPLE, (blueBase.getMinX() + blueBase.getMaxX()) / 2,
                (blueBase.getMinZ() + blueBase.getMaxZ()) / 2);
        kit.wound(purple, 0.01);
        kit.ticks(T);
        assertThat(purple.alive).as("killed by Blue's base").isFalse();
        assertThat(mode.score(BLUE)).isZero();
    }

    @Test
    void aTankAndTheCentreThatKillEachOtherByTheirBodiesGiveThePointToTheSideThatHeldIt() {
        mode.matchStarted();
        mode.setRunning(true);
        centre.team = RED;
        kit.wound(centre, 0.1);
        Tank blue = kit.teamTank(20, BLUE, 100, 0);
        kit.place(blue, centre.x + centre.radius + blue.radius - 0.1, centre.z);
        kit.unprotect(blue);
        kit.wound(blue, 0.1);
        kit.ticks(1);
        assertThat(blue.alive).isFalse();
        assertThat(centre.team).as("Blue dealt the most damage").isEqualTo(BLUE);
        assertThat(mode.score(RED)).as("the kill was Red's centre's").isEqualTo(2);
        assertThat(mode.score(BLUE)).isZero();
    }

    /** In one tick a Blue tank kills a Green one at (x, 0) and a Red tank a Purple one at (−x, 0), by their bodies (2 points each). */
    private void killsInOneTick(int firstId, double x) {
        Tank blue = kit.teamTank(firstId, BLUE, x, 0);
        Tank green = kit.teamTank(firstId + 1, GREEN, x + blue.radius * 2 - 0.1, 0);
        Tank red = kit.teamTank(firstId + 2, RED, -x, 0);
        Tank purple = kit.teamTank(firstId + 3, PURPLE, -x + red.radius * 2 - 0.1, 0);
        kit.unprotect(blue, green, red, purple);
        kit.wound(green, 0.1);
        kit.wound(purple, 0.1);
        kit.ticks(1);
        assertThat(green.alive || purple.alive).isFalse();
    }

    /** The place of Blue, Red, Green and Purple when this team won (0: nobody). */
    private int[] places(int winner) {
        return new int[] {mode.place(BLUE, winner), mode.place(RED, winner), mode.place(GREEN, winner), mode.place(PURPLE, winner)};
    }

    private void hold(int team, int seconds) {
        centre.team = team;
        kit.ticks(seconds * T);
        centre.team = Codes.TEAM_NONE;
    }

    private Tank centre() {
        return kit.world.tank(mode.dominators().get(0).getTankId());
    }
}
