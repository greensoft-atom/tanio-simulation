package io.tanio.gameserver.sim;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.Stat;
import io.tanio.gameserver.world.Bullets;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** A whole world: the same seed and the same inputs give the same world (realtime-and-rooms.md §5.3, §12); choices. */
class WorldTest {

    @Test
    void theSameSeedAndInputsGiveTheSameWorld() {
        String first = play(42);
        String second = play(42);
        assertThat(second).isEqualTo(first);
        assertThat(play(43)).isNotEqualTo(first);
    }

    @Test
    void aNewWorldHasExactShareOfShapesAndAllGems() {
        SimKit kit = new SimKit(7, true);
        int[] perType = new int[3];
        for (int s = 0; s < kit.world.shapes.count(); s++) {
            perType[kit.world.shapes.type[s].getIndex()]++;
        }
        assertThat(perType).containsExactly(240, 100, 60);
        for (int g = 0; g < kit.world.gems.count(); g++) {
            assertThat(kit.world.gems.isThere(g)).isTrue();
        }
    }

    @Test
    void choicesFollowLevelTreeAndUnlockedClasses() {
        SimKit kit = new SimKit(1, false);
        Tank tank = kit.tank(1, 0, 0);
        ProgressionSystem progression = kit.sim.progression();
        int doubleGun = SimKit.DATA.getClasses().find("DoubleCanon").get().getIndex();
        int tripleGun = SimKit.DATA.getClasses().find("TripleCanon").get().getIndex();

        assertThat(progression.chooseClass(tank, doubleGun)).as("level 1 is too low").isFalse();
        tank.exp = kit.world.battle.getLevels().totalExp(15);
        kit.ticks(1);
        assertThat(tank.level).isEqualTo(15);
        assertThat(progression.classChoices(tank) & 1L << doubleGun).isNotZero();
        assertThat(progression.chooseClass(tank, tripleGun)).as("not a child of Simple").isFalse();
        assertThat(progression.chooseClass(tank, doubleGun)).isTrue();
        assertThat(tank.tankClass.getId()).isEqualTo("DoubleCanon");

        int points = tank.unspent;
        assertThat(progression.addStat(tank, Stat.RELOAD.ordinal(), 60)).isTrue();
        assertThat(tank.points[Stat.RELOAD.ordinal()]).isEqualTo(Math.min(points, 10));
        assertThat(progression.chooseBuff(tank, 0)).as("buff from level 60").isFalse();
    }

    @Test
    void aClassThatIsntUnlockedCantBeChosen() {
        SimKit kit = new SimKit(1, false);
        Tank tank = new Tank(1, new io.tanio.gameserver.world.Profile(5, false, "P", 1, 0, "", "", "", 1L, new double[8]));
        kit.world.addTank(tank);
        kit.sim.lives().start(tank, 15);
        int doubleGun = SimKit.DATA.getClasses().find("DoubleCanon").get().getIndex();

        assertThat(kit.sim.progression().classChoices(tank)).isZero();
        assertThat(kit.sim.progression().chooseClass(tank, doubleGun)).isFalse();
    }

    @Test
    void aNewLifeStartsAtItsLevelWithThatLevelsExpAndPoints() {
        SimKit kit = new SimKit(1, true);
        Tank tank = kit.tank(1, 0, 0);
        kit.sim.lives().start(tank, 14);

        assertThat(tank.level).isEqualTo(14);
        assertThat(tank.exp).isEqualTo(kit.world.battle.getLevels().totalExp(14));
        assertThat(tank.unspent).isEqualTo(kit.world.battle.getLevels().skillPointsAt(14));
        assertThat(tank.tankClass.getId()).isEqualTo("SimpleCanon");
        assertThat(tank.health).isEqualTo(tank.maxHealth);
        assertThat(tank.protectedNow).isTrue();
    }

    /** Five tanks that drive in circles and fire for 30 s in a full room; the state as text. */
    private static String play(long seed) {
        SimKit kit = new SimKit(seed, true);
        Tank[] tanks = new Tank[5];
        for (int i = 0; i < tanks.length; i++) {
            tanks[i] = kit.tank(i + 1, -40 + 20 * i, (i % 2) * 10);
            kit.unprotect(tanks[i]);
            tanks[i].exp = kit.world.battle.getLevels().totalExp(20 + i * 5);
        }
        for (int t = 0; t < 600; t++) {
            for (int i = 0; i < tanks.length; i++) {
                double angle = (t * 3 + i * 70) % 360;
                kit.hold(tanks[i], (int) (127 * Math.sin(Math.toRadians(angle))), (int) (127 * Math.cos(Math.toRadians(angle))),
                        (angle + 90 * i) % 360, t % 7 != i);
            }
            kit.ticks(1);
            if (t == 100) {
                kit.sim.progression().chooseClass(tanks[2], SimKit.DATA.getClasses().find("Sniper").get().getIndex());
            }
        }
        return state(kit.world);
    }

    private static String state(World world) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank t = world.tanks[world.tankIds.get(i)];
            text.append(t.id).append(' ').append(t.alive).append(' ').append(t.x).append(' ').append(t.z).append(' ').append(t.vx)
                    .append(' ').append(t.health).append(' ').append(t.exp).append(' ').append(t.kills).append(' ').append(t.shapes)
                    .append(' ').append(t.tankClass.getId()).append('\n');
        }
        Bullets b = world.bullets;
        for (int s = 0; s < b.size(); s++) {
            text.append(b.id[s]).append(' ').append(b.x[s]).append(' ').append(b.z[s]).append(' ').append(b.used[s]).append('\n');
        }
        text.append(Arrays.toString(world.shapes.health)).append(Arrays.toString(world.shapes.x));
        return text.toString();
    }
}
