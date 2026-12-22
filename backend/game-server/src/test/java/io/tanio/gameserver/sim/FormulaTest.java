package io.tanio.gameserver.sim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.tanio.game.data.Buff;
import io.tanio.game.data.Stat;
import io.tanio.game.data.TankClass;
import io.tanio.game.protocol.Values;
import io.tanio.gameserver.world.Bullets;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import org.junit.jupiter.api.Test;

/** The formulas give the client's numbers (realtime-and-rooms.md §12, movement-and-physics.md §2, §3, tank-classes.md §4, §8). */
class FormulaTest {

    private final SimKit kit = new SimKit(1, false);

    @Test
    void simpleReachesItsTopSpeedOf11() {
        Tank tank = kit.tank(1, 0, 0);
        kit.hold(tank, 127, 0, 0, false);
        kit.ticks(300);

        assertThat(tank.vx).isCloseTo(11.0, within(1e-6));
        assertThat(tank.vz).isCloseTo(0, within(1e-9));
    }

    @Test
    void simpleMoves28Point1UnitsIn3SecondsFromStandstill() {
        Tank tank = kit.tank(1, 0, 0);
        kit.hold(tank, 0, 127, 0, false);
        kit.ticks(60);

        assertThat(tank.z).isCloseTo(28.1, within(0.05));
    }

    @Test
    void aMoveLongerThanOneCountsAsOne() {
        Tank tank = kit.tank(1, 0, 0);
        kit.hold(tank, 127, 127, 0, false);
        kit.ticks(300);

        assertThat(Math.hypot(tank.vx, tank.vz)).isCloseTo(11.0, within(1e-6));
    }

    @Test
    void theBorderStopsTheTankAndItsVelocityTowardIt() {
        Tank tank = kit.tank(1, 197, 0);
        kit.hold(tank, 127, 0, 0, false);
        kit.ticks(40);

        assertThat(tank.x).isEqualTo(199);
        assertThat(tank.vx).isZero();
    }

    @Test
    void theSpeedLimitLeavesOutTheBuffButNotTheBonus() {
        double[] bonus = new double[Stat.values().length];
        bonus[Stat.MOVEMENT_SPEED.ordinal()] = 10;
        Tank tank = kit.tank(1, 0, 0, false, bonus);
        kit.becomeClass(tank, "SimpleCanon", 60);
        tank.buff = agility().getIndex();
        kit.sim.stats().update(tank);

        assertThat(tank.stat(Stat.MOVEMENT_SPEED)).isCloseTo(25 * 1.1 * 1.4, within(1e-9));
        assertThat(tank.speedLimit).isCloseTo(0.5 * (25 * 1.1 + 1.5), within(1e-9));
        kit.hold(tank, 127, 0, 0, false);
        kit.ticks(100);
        assertThat(tank.vx).isCloseTo(tank.speedLimit, within(1e-6));
    }

    @Test
    void theStatFormulaHasLevelBonusAndBuff() {
        double[] bonus = new double[Stat.values().length];
        bonus[Stat.MAX_HEALTH.ordinal()] = 10;
        bonus[Stat.PENETRATION.ordinal()] = 20;
        Tank tank = kit.tank(1, 0, 0, false, bonus);
        kit.becomeClass(tank, "SimpleCanon", 30);
        tank.points[Stat.MAX_HEALTH.ordinal()] = 5;
        tank.points[Stat.PENETRATION.ordinal()] = 2;
        tank.buff = protection().getIndex();
        kit.sim.stats().update(tank);

        // ((60 + 5 × 20 + 10 × 29) × 1.1) × 1.4
        assertThat(tank.maxHealth).isCloseTo(693.0, within(1e-9));
        // ((1 + 2 × 0.5) × 1.2) × 1.2 and, against bullets, without the bonus: 2 × 1.2
        assertThat(tank.stat(Stat.PENETRATION)).isCloseTo(2.88, within(1e-9));
        assertThat(tank.penetrationFight).isCloseTo(2.4, within(1e-9));
        assertThat(tank.scale).isCloseTo(0.5 + 0.011 * 29, within(1e-12));
        assertThat(tank.radius).isCloseTo(2 * tank.scale, within(1e-12));
    }

    @Test
    void healthRisesWithMaxHealthAtALevelUp() {
        Tank tank = kit.tank(1, 0, 0);
        tank.health = 30;
        tank.lastDamageTick = kit.world.tick + 1;
        tank.exp = kit.world.battle.getLevels().totalExp(2);
        kit.ticks(1);

        assertThat(tank.level).isEqualTo(2);
        assertThat(tank.maxHealth).isEqualTo(70);
        assertThat(tank.health).isCloseTo(40, within(1e-9));
        assertThat(tank.unspent).isEqualTo(2);
    }

    @Test
    void theRespawnLevelIsHalfTheLevelMinusOne() {
        Tank tank = kit.tank(1, 0, 0);
        int[][] cases = {{1, 1}, {2, 1}, {3, 1}, {4, 1}, {5, 2}, {30, 14}, {45, 22}, {70, 34}};
        for (int[] c : cases) {
            tank.deathLevel = c[0];
            assertThat(kit.sim.lives().respawnLevel(tank)).as("level %d", c[0]).isEqualTo(c[1]);
        }
    }

    @Test
    void aBulletFliesByTheDistanceFormulaFromItsRoundedStart() {
        Tank tank = kit.tank(1, 10.003, -20.004);
        kit.hold(tank, 0, 0, 90, true);
        kit.ticks(1);
        kit.release(tank);

        Bullets bullets = kit.world.bullets;
        assertThat(bullets.size()).isEqualTo(1);
        assertThat(kit.world.events.volleyX.get(0)).isEqualTo(Values.pos(10.003));
        double startX = Values.posToUnits(Values.pos(10.003)) + 3.5 * 0.5;
        double startZ = Values.posToUnits(Values.pos(-20.004));
        assertThat(bullets.startX[0]).isCloseTo(startX, within(1e-9));
        assertThat(bullets.startZ[0]).isCloseTo(startZ, within(1e-9));
        assertThat(bullets.radius[0]).isCloseTo(0.5 * 1.2 * 0.5, within(1e-12));
        for (int ticks : new int[] {10, 20}) {
            kit.ticks(10);
            double t = ticks * World.TICK;
            double expected = t <= 10 / 12.0 ? 19 * t - 6 * t * t : 9 * t + 10 * (10 / 12.0) / 2;
            assertThat(bullets.x[0] - startX).as("after %d ticks", ticks).isCloseTo(expected, within(1e-9));
        }
    }

    @Test
    void aBulletEndsAfter5Seconds() {
        Tank tank = kit.tank(1, 0, 0);
        kit.hold(tank, 0, 0, 0, true);
        kit.ticks(1);
        kit.release(tank);
        kit.ticks(99);
        assertThat(kit.world.bullets.size()).isEqualTo(1);
        kit.ticks(1);
        assertThat(kit.world.bullets.size()).isZero();
    }

    @Test
    void aFastBulletStopsAtItsRangeForOneTickThenEnds() {
        Tank tank = kit.tank(1, 0, -150);
        kit.points(tank, Stat.BULLET_SPEED, 10);
        kit.hold(tank, 0, 0, 0, true);
        kit.ticks(1);
        kit.release(tank);
        Bullets bullets = kit.world.bullets;
        double startZ = bullets.startZ[0];
        // 19 u/s: 19 t + 4.17 = 60 at t = 2.94 s, so the range is reached in tick 59 after the shot
        kit.ticks(59);
        assertThat(bullets.size()).isEqualTo(1);
        assertThat(bullets.z[0] - startZ).isCloseTo(60, within(1e-9));
        kit.ticks(1);
        assertThat(bullets.size()).isZero();
    }

    @Test
    void volleysComeAtTheExactReloadRateAndTheFirstAtOnce() {
        for (String classId : new String[] {"SimpleCanon", "MachineGun", "SuperSniper", "QuadStraightCanon"}) {
            SimKit k = new SimKit(1, false);
            Tank tank = k.tank(1, 0, 0);
            k.becomeClass(tank, classId, 30);
            k.points(tank, Stat.RELOAD, 3);
            tank.fireClock = tank.reloadPeriod();
            double period = tank.reloadPeriod();
            k.hold(tank, 0, 0, 0, true);
            int volleys = 0;
            for (int t = 0; t < 1000; t++) {
                k.ticks(1);
                if (k.world.events.volleyTank.size() > 0) {
                    // volley n comes in the first tick at or after n periods
                    long expected = (long) Math.ceil(volleys * period / World.TICK - 1e-6);
                    assertThat((long) t).as("%s volley %d", classId, volleys).isEqualTo(expected);
                    volleys++;
                }
            }
            assertThat(volleys).as(classId).isEqualTo((int) Math.floor(999 * World.TICK / period + 1e-9) + 1);
        }
    }

    @Test
    void aReloadOfExactlyHalfASecondFiresEvery10TicksNotLater() {
        Tank tank = kit.tank(1, 0, 0);
        kit.becomeClass(tank, "Sniper", 15);
        kit.points(tank, Stat.RELOAD, 5);
        assertThat(tank.reloadPeriod()).isEqualTo(0.5);
        tank.fireClock = 0.5;
        kit.hold(tank, 0, 0, 0, true);
        for (int t = 0; t <= 100; t++) {
            kit.ticks(1);
            assertThat(kit.world.events.volleyTank.size()).as("tick %d", t).isEqualTo(t % 10 == 0 ? 1 : 0);
        }
    }

    @Test
    void recoilPushesByTheNetPushOfTheClass() {
        assertThat(recoil("SimpleCanon")).isCloseTo(-1.5, within(1e-9));
        assertThat(recoil("Hunter")).isCloseTo(-4.5, within(1e-9));
        assertThat(recoil("DualHunter")).isCloseTo(-5.196, within(1e-3));
        assertThat(recoil("BackTrack")).isCloseTo(0.65, within(1e-2));
        assertThat(recoil("FlankCanon")).isCloseTo(0, within(1e-9));
        assertThat(recoil("OctagonCanon")).isCloseTo(0, within(1e-9));
        assertThat(recoil("SuperbSniper")).isCloseTo(-2, within(1e-9));
    }

    /** The velocity change along the aim (up) of one volley of a tank at rest. */
    private double recoil(String classId) {
        SimKit k = new SimKit(1, false);
        Tank tank = k.tank(1, 0, 0);
        k.becomeClass(tank, classId, 45);
        new WeaponSystem(k.world).fire(tank);
        assertThat(tank.vx).as(classId + " sideways").isCloseTo(0, within(1e-9));
        return tank.vz;
    }

    @Test
    void bulletsOfAVolleyHaveConsecutiveIdsInBarrelOrder() {
        Tank tank = kit.tank(1, 0, 0);
        kit.becomeClass(tank, "OctagonCanon", 45);
        kit.hold(tank, 0, 0, 0, true);
        kit.ticks(1);

        TankClass octo = tank.tankClass;
        Bullets bullets = kit.world.bullets;
        assertThat(bullets.size()).isEqualTo(octo.getBarrels().size());
        int first = kit.world.events.volleyFirstBullet.get(0);
        for (int i = 0; i < bullets.size(); i++) {
            assertThat(bullets.id[i]).isEqualTo((first + i) & 0xFFFF);
            double angle = Math.toRadians(octo.getBarrels().get(i).getAngle());
            assertThat(bullets.dirX[i]).isCloseTo(Math.sin(angle), within(1e-9));
            assertThat(bullets.dirZ[i]).isCloseTo(Math.cos(angle), within(1e-9));
        }
    }

    @Test
    void healthComesBack5SecondsAfterTheLastDamage() {
        Tank tank = kit.tank(1, 0, 0);
        tank.protectedNow = false;
        tank.health = 30;
        tank.lastDamageTick = kit.world.tick;
        kit.ticks(99);
        assertThat(tank.health).isEqualTo(30);
        kit.ticks(1);
        // 3 % of 60 per second, for one tick
        assertThat(tank.health).isCloseTo(30 + 60 * 0.03 * 0.05, within(1e-9));
    }

    @Test
    void protectionEndsAfter10SecondsOrWhenTheTankMoves() {
        Tank still = kit.tank(1, 0, 0);
        Tank moving = kit.tank(2, 100, 100);
        kit.hold(moving, 0, 0, 45, false);
        kit.ticks(1);
        assertThat(moving.protectedNow).isTrue();
        kit.hold(moving, 50, 0, 45, false);
        kit.ticks(1);
        assertThat(moving.protectedNow).isFalse();
        kit.ticks(197);
        assertThat(still.protectedNow).isTrue();
        kit.ticks(1);
        assertThat(still.protectedNow).isFalse();
    }

    private static Buff agility() {
        return SimKit.DATA.getBuffs().stream().filter(b -> b.getId().equals("AGILITY")).findFirst().get();
    }

    private static Buff protection() {
        return SimKit.DATA.getBuffs().stream().filter(b -> b.getId().equals("PROTECTION")).findFirst().get();
    }
}
