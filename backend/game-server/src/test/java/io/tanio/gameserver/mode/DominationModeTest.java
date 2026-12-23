package io.tanio.gameserver.mode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.Values;
import io.tanio.gameserver.sim.SimKit;
import io.tanio.gameserver.world.Tank;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The dominators of Domination (game-modes.md §8, D163, D171), on a map without shapes. */
class DominationModeTest {

    private static final int BLUE = Codes.TEAM_BLUE;
    private static final int RED = Codes.TEAM_RED;
    private static final int T = Protocol.TICK_RATE;
    private static final ModeRules.Domination RULES = SimKit.DATA.mode(Mode.DOMINATION).getDomination();

    private final SimKit kit = new SimKit(7L, SimKit.teamsWithThings(Mode.DOMINATION, 0, 0));
    private final DominationMode mode = (DominationMode) kit.sim.mode();
    /** A, B, C, D */
    private final List<Tank> dominators = dominators();

    @Test
    void aNewWorldHasFourNeutralDominatorsThatStandStill() {
        assertThat(dominators).hasSize(4);
        Tank normal = kit.teamTank(20, BLUE, 0, 0);
        kit.becomeClass(normal, RULES.getTankClass(), RULES.getLevel());
        for (int i = 0; i < 4; i++) {
            Tank d = dominators.get(i);
            ModeRules.Dominator place = RULES.getDominators().get(i);
            assertThat(d.profile.getNickname()).isEqualTo("Dominator " + place.getName());
            assertThat(d.isBot()).isTrue();
            assertThat(d.team).isEqualTo(Codes.TEAM_NONE);
            assertThat(d.alive).isTrue();
            assertThat(d.protectedNow).as("a dominator can be hurt at once").isFalse();
            assertThat(d.tankClass.getId()).isEqualTo(RULES.getTankClass());
            assertThat(d.level).isEqualTo(RULES.getLevel());
            assertThat(d.maxHealth / normal.maxHealth).as("the health factor").isCloseTo(RULES.getHealthFactor(), within(1e-9));
            assertThat(d.health).isEqualTo(d.maxHealth);
            assertThat(d.x).isEqualTo(place.getX());
            assertThat(d.z).isEqualTo(place.getZ());
        }

        Tank a = dominators.get(0);
        Tank pusher = kit.teamTank(21, RED, a.x + a.radius, a.z);
        kit.unprotect(pusher);
        kit.hold(pusher, -127, 0, 270, false);
        kit.ticks(2 * T);
        assertThat(a.x).as("a tank that rams it doesn't move it").isEqualTo(RULES.getDominators().get(0).getX());
        assertThat(a.z).isEqualTo(RULES.getDominators().get(0).getZ());
    }

    @Test
    void aNeutralOneDoesntShootAHeldOneShootsTheNearestEnemyInRangeThatItSees() {
        Tank a = dominators.get(0);
        Tank far = kit.teamTank(20, RED, a.x + RULES.getRange() + 5, a.z);
        Tank near = kit.teamTank(21, RED, a.x, a.z - 30);
        Tank friend = kit.teamTank(22, BLUE, a.x + 10, a.z);
        kit.ticks(1);
        assertThat(a.firing).as("neutral").isFalse();

        a.team = BLUE;
        kit.ticks(1);
        assertThat(a.firing).isTrue();
        assertThat(a.aim).as("at the nearer red tank, not at its own team").isEqualTo(Values.ang16(Math.atan2(0, -30)));

        near.camouflaged = true;
        near.camouflageEndTick = kit.world.tick + 100 * T;
        kit.ticks(1);
        assertThat(a.firing).as("the camouflaged one is hidden, the other out of range").isFalse();
        assertThat(far.alive && friend.alive).isTrue();
    }

    @Test
    void atZeroHealthItGoesToTheTeamThatDealtTheMostDamageInTheWindow() {
        Tank d = dominators.get(1);
        Tank blue = kit.teamTank(20, BLUE, 0, 0);
        Tank red = kit.teamTank(21, RED, 50, 0);
        mode.tankHit(d, blue, 100);
        mode.tankHit(d, red, 60);
        assertThat(mode.keepsAlive(d, red)).isTrue();
        assertThat(d.team).as("Blue dealt more").isEqualTo(BLUE);
        assertThat(d.health).isEqualTo(d.maxHealth);

        mode.tankHit(d, red, 500);
        kit.ticks((RULES.getCaptureWindowSeconds() + 1) * T);
        mode.tankHit(d, blue, 10);
        assertThat(mode.keepsAlive(d, red)).isTrue();
        assertThat(d.team).as("Red's damage is out of the window").isEqualTo(BLUE);

        assertThat(mode.keepsAlive(d, red)).isTrue();
        assertThat(d.team).as("no damage in the window: the killer's team").isEqualTo(RED);
        assertThat(mode.keepsAlive(blue, red)).as("other tanks die").isFalse();
    }

    @Test
    void aDominatorNeitherTriggersAMineNorTakesItsBlast() {
        Tank d = dominators.get(1);
        d.team = RED;
        Tank layer = kit.teamTank(20, BLUE, d.x - RULES.getRange() - 20, d.z);
        double mineX = d.x + d.radius + 0.5; // within the reach of the dominator's body and of the blast
        long tick = kit.world.tick;
        kit.world.mines.add(layer, mineX, d.z, tick, tick + 60L * T);
        kit.ticks(1);
        assertThat(kit.world.mines.size()).as("the dominator doesn't trigger it").isEqualTo(1);

        Tank red = kit.teamTank(21, RED, mineX + 2, d.z); // touches the mine, not the dominator
        kit.unprotect(red);
        double health = d.health;
        kit.ticks(1);
        assertThat(kit.world.mines.size()).as("an enemy tank triggers it").isZero();
        assertThat(red.health).isLessThan(red.maxHealth);
        assertThat(d.health).as("no blast for a part of the map").isEqualTo(health);
    }

    @Test
    void ramItToZeroAndItChangesHandsWithoutDying() {
        Tank d = dominators.get(2);
        kit.wound(d, 0.5);
        Tank red = kit.teamTank(20, RED, d.x + d.radius, d.z);
        kit.unprotect(red);
        double exp = red.exp;
        kit.ticks(1);
        assertThat(d.alive).isTrue();
        assertThat(d.team).isEqualTo(RED);
        assertThat(d.health).isEqualTo(d.maxHealth);
        assertThat(red.kills).as("no kill and no exp for a dominator").isZero();
        assertThat(red.exp).isEqualTo(exp);
        assertThat(kit.world.events.endedLives).noneMatch(life -> life.getTank() == d);
    }

    @Test
    void aTeamThatHoldsAllOfThemForTheHoldTimeWins() {
        mode.matchStarted();
        mode.setRunning(true);
        hold(BLUE, BLUE, BLUE, RED);
        kit.ticks(10 * T);
        assertThat(mode.score(BLUE)).isEqualTo(3);
        assertThat(mode.score(RED)).isEqualTo(1);
        hold(BLUE, BLUE, BLUE, BLUE);
        kit.ticks(RULES.getHoldAllSeconds() * T);
        assertThat(mode.winnerNow()).as("one tick short").isZero();
        hold(BLUE, BLUE, RED, BLUE);
        kit.ticks(1);
        hold(BLUE, BLUE, BLUE, BLUE);
        kit.ticks(RULES.getHoldAllSeconds() * T);
        assertThat(mode.winnerNow()).as("the clock started again").isZero();
        kit.ticks(1);
        assertThat(mode.winnerNow()).isEqualTo(BLUE);

        mode.matchStarted();
        assertThat(mode.winnerNow()).isZero();
        assertThat(mode.dominators()).extracting(RoomMessages.DominatorState::getTeam).containsOnly(Codes.TEAM_NONE);
        assertThat(mode.dominators()).extracting(RoomMessages.DominatorState::getTankId)
                .containsExactly(dominators.get(0).id, dominators.get(1).id, dominators.get(2).id, dominators.get(3).id);
    }

    @Test
    void nothingCountsWhileTheMatchIsntRunning() {
        mode.matchStarted();
        hold(BLUE, BLUE, BLUE, BLUE);
        kit.ticks(RULES.getHoldAllSeconds() * T + 10);
        assertThat(mode.winnerNow()).isZero();
        assertThat(mode.score(BLUE)).as("the score shows who holds what").isEqualTo(4);
    }

    @Test
    void atTheTimeLimitTheTeamThatHoldsMoreWinsThenTheOneThatHeldLonger() {
        mode.matchStarted();
        mode.setRunning(true);
        hold(RED, RED, RED, BLUE);
        kit.ticks(1);
        assertThat(mode.winnerAtTime()).isEqualTo(RED);
        hold(BLUE, BLUE, RED, RED);
        assertThat(mode.winnerAtTime()).as("2 each; Red held 3 for a tick, Blue 1").isEqualTo(RED);
        kit.ticks(1);
        assertThat(mode.winnerAtTime()).as("Red 5, Blue 3 dominator-ticks").isEqualTo(RED);
        hold(BLUE, BLUE, BLUE, RED);
        kit.ticks(1);
        hold(BLUE, BLUE, RED, RED);
        assertThat(mode.winnerAtTime()).as("6 each: a draw").isZero();
        hold(Codes.TEAM_NONE, Codes.TEAM_NONE, Codes.TEAM_NONE, Codes.TEAM_NONE);
        assertThat(mode.winnerAtTime()).as("nobody holds one, 6 each").isZero();
    }

    private void hold(int a, int b, int c, int d) {
        dominators.get(0).team = a;
        dominators.get(1).team = b;
        dominators.get(2).team = c;
        dominators.get(3).team = d;
    }

    private List<Tank> dominators() {
        List<Tank> list = new ArrayList<>();
        for (int i = 0; i < kit.world.tankIds.size(); i++) {
            Tank tank = kit.world.tanks[kit.world.tankIds.get(i)];
            if (tank.dominator) {
                list.add(tank);
            }
        }
        return list;
    }
}
