package io.tanio.gameserver.mode;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.Mode;
import io.tanio.game.protocol.Codes;
import io.tanio.gameserver.sim.SimKit;
import io.tanio.gameserver.world.Bullets;
import io.tanio.gameserver.world.Tank;
import org.junit.jupiter.api.Test;

/** The tag of Tag (game-modes.md §10, D176) in the simulation, on a map without shapes. */
class TagModeTest {

    private static final int BLUE = Codes.TEAM_BLUE;
    private static final int RED = Codes.TEAM_RED;

    private final SimKit kit = new SimKit(7L, SimKit.teamsWithThings(Mode.TAG, 0, 0));
    private final TagMode mode = (TagMode) kit.sim.mode();

    @Test
    void twoTanksThatKillEachOtherInOneTickSwapTheirTeams() {
        mode.setRunning(true);
        Tank blue = kit.teamTank(20, BLUE, 0, 0);
        Tank red = kit.teamTank(21, RED, blue.radius * 2 - 0.1, 0);
        kit.wound(blue, 0.1);
        kit.wound(red, 0.1);
        kit.ticks(1);
        assertThat(blue.alive || red.alive).as("the bodies killed both").isFalse();
        assertThat(kit.world.events.deathVictim.size()).isEqualTo(2);
        assertThat(blue.team).as("each is on the other's team, whatever the order of the deaths").isEqualTo(RED);
        assertThat(red.team).isEqualTo(BLUE);
        assertThat(kit.world.events.teamChanged.size()).isEqualTo(2);
        assertThat(mode.score(BLUE)).isEqualTo(1);
        assertThat(mode.winnerNow()).isZero();
    }

    @Test
    void aTaggedTankLosesItsBulletsInFlightAndAKillOutsideAMatchTagsNobody() {
        Tank shooter = kit.teamTank(20, RED, -60, 0);
        kit.unprotect(shooter);
        kit.hold(shooter, 0, 0, 0, true); // up, away from everybody
        kit.ticks(10);
        kit.release(shooter);
        kit.place(shooter, -60, 0); // no recoil speed
        assertThat(ownBullets(shooter)).as("in flight").isPositive();
        Tank rammer = kit.teamTank(21, BLUE, shooter.x + shooter.radius * 2 - 0.1, shooter.z);
        kit.unprotect(rammer);
        kit.wound(shooter, 0.1);
        kit.ticks(1);
        assertThat(shooter.alive).isFalse();
        assertThat(shooter.team).as("free play").isEqualTo(RED);

        Tank again = kit.teamTank(22, RED, 60, 0);
        kit.unprotect(again);
        kit.hold(again, 0, 0, 0, true);
        kit.ticks(10);
        kit.release(again);
        kit.place(again, 60, 0);
        mode.setRunning(true);
        assertThat(ownBullets(again)).isPositive();
        kit.place(rammer, again.x + again.radius * 2 - 0.1, again.z);
        kit.wound(again, 0.1);
        kit.ticks(1);
        assertThat(again.alive).isFalse();
        assertThat(again.team).isEqualTo(BLUE);
        assertThat(ownBullets(again)).as("they would hurt and tag its old teammates").isZero();
        assertThat(kit.world.events.bulletEndId.size()).isPositive();
    }

    /** The bullets of the tank that haven't ended. */
    private int ownBullets(Tank tank) {
        Bullets b = kit.world.bullets;
        int count = 0;
        for (int slot = 0; slot < b.size(); slot++) {
            if (!b.ended[slot] && b.ownerId[slot] == tank.id) {
                count++;
            }
        }
        return count;
    }
}
