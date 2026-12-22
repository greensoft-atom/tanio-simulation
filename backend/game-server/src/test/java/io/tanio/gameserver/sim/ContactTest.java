package io.tanio.gameserver.sim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.tanio.game.data.Stat;
import io.tanio.game.protocol.Codes;
import io.tanio.game.result.EndReason;
import io.tanio.gameserver.world.EndedLife;
import io.tanio.gameserver.world.Tank;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Contacts and their damage (movement-and-physics.md §4, tank-classes.md §5, §6, realtime-and-rooms.md §12). */
class ContactTest {

    @Test
    void sweptCirclesFindATargetBetweenTwoTicks() {
        assertThat(Sweep.circles(0, -3, 0, 3, 0, 0, 0, 0, 0.5)).isCloseTo(2.5 / 6, within(1e-12));
        assertThat(Sweep.circles(0, -3, 0, 3, 2, 0, 2, 0, 0.5)).isEqualTo(Sweep.MISS);
        assertThat(Sweep.circles(0, 0, 1, 0, 0.2, 0, 0.2, 0, 0.5)).isZero();
        assertThat(Sweep.circleBox(-3, 0, 3, 0, 0.3, 0, 0, 1)).isCloseTo(1.7 / 6, within(1e-12));
        assertThat(Sweep.circleBox(-3, 2, 3, 2, 0.3, 0, 0, 1)).isEqualTo(Sweep.MISS);
    }

    @Test
    void aFastBulletNeverJumpsOverATank() {
        SimKit kit = new SimKit(1, false);
        double[] bonus = new double[Stat.values().length];
        bonus[Stat.BULLET_SPEED.ordinal()] = 400;
        Tank shooter = kit.tank(1, 0, 0, false, bonus);
        Tank target = kit.tank(2, 0, 30);
        kit.unprotect(target);
        assertThat(shooter.stat(Stat.BULLET_SPEED)).isEqualTo(45);
        fireOnce(kit, shooter, 0);
        List<Integer> ends = runAndCollectBulletEnds(kit, 30);

        assertThat(target.health).isCloseTo(60 - 7, within(1e-9));
        assertThat(ends).hasSize(1);
        assertThat(kit.world.bullets.size()).isZero();
    }

    @Test
    void aBulletWithPenetration6PassesOneTankAndEndsInTheSecondHurtingEachOnce() {
        SimKit kit = new SimKit(1, false);
        Tank shooter = kit.tank(1, 0, 0);
        kit.points(shooter, Stat.PENETRATION, 10);
        Tank first = kit.tank(2, 0, 15);
        Tank second = kit.tank(3, 0, 30);
        kit.unprotect(first, second);
        fireOnce(kit, shooter, 0);
        List<Integer> ends = runAndCollectBulletEnds(kit, 60);

        assertThat(first.health).isCloseTo(53, within(1e-9));
        assertThat(second.health).isCloseTo(53, within(1e-9));
        assertThat(ends).hasSize(1);
        assertThat(first.lastTankDamageTick).isPositive();
    }

    @Test
    void aHitPushesTheTargetAwayFromTheBullet() {
        SimKit kit = new SimKit(1, false);
        Tank shooter = kit.tank(1, 0, 0);
        Tank target = kit.tank(2, 0, 10);
        kit.unprotect(target);
        fireOnce(kit, shooter, 0);
        for (int i = 0; i < 20 && target.health == 60; i++) {
            kit.ticks(1);
        }
        assertThat(target.health).isEqualTo(53);
        assertThat(target.vz).isCloseTo(3, within(1e-9));
        assertThat(target.vx).isCloseTo(0, within(0.5));
    }

    @Test
    void bulletsOfEqualPenetrationDestroyEachOther() {
        SimKit kit = new SimKit(1, false);
        Tank a = kit.tank(1, 0, -20);
        Tank b = kit.tank(2, 0, 20);
        kit.hold(a, 0, 0, 0, true);
        kit.hold(b, 0, 0, 180, true);
        kit.ticks(1);
        kit.release(a);
        kit.release(b);
        List<Integer> ends = runAndCollectBulletEnds(kit, 60);

        assertThat(ends).hasSize(2);
        assertThat(a.health).isEqualTo(60);
        assertThat(b.health).isEqualTo(60);
    }

    @Test
    void theStrongerBulletFliesOnAndHitsTheTank() {
        SimKit kit = new SimKit(1, false);
        Tank strong = kit.tank(1, 0, -20);
        kit.points(strong, Stat.PENETRATION, 10);
        Tank weak = kit.tank(2, 0, 20);
        kit.unprotect(weak);
        kit.hold(strong, 0, 0, 0, true);
        kit.hold(weak, 0, 0, 180, true);
        kit.ticks(1);
        kit.release(strong);
        kit.release(weak);
        List<Integer> ends = runAndCollectBulletEnds(kit, 99);

        assertThat(ends).hasSize(1);
        assertThat(weak.health).isCloseTo(53, within(1e-9));
        assertThat(strong.health).isEqualTo(60);
    }

    @Test
    void rammingHurtsBothOnceAndPushesEachAwayFromTheOther() {
        SimKit kit = new SimKit(1, false);
        Tank a = kit.tank(1, -6, 0);
        Tank b = kit.tank(2, 6, 0);
        kit.hold(a, 127, 0, 90, false);
        kit.hold(b, -127, 0, 270, false);
        double before = a.vx;
        for (int i = 0; i < 60 && a.health == 60; i++) {
            before = a.vx;
            kit.ticks(1);
        }
        // the push of 3 comes after this tick's movement; things pass through each other, as in the original
        assertThat(a.vx).isCloseTo(11 + (before - 11) * kit.kept() - 3, within(1e-9));
        assertThat(b.vx).isCloseTo(-a.vx, within(1e-9));
        kit.ticks(40);
        assertThat(a.health).isCloseTo(55, within(1e-9));
        assertThat(b.health).isCloseTo(55, within(1e-9));
    }

    @Test
    void aTankThatTouchesAShapeLoses3AndIsPushedBackBy10() {
        SimKit kit = new SimKit(1, SimKit.withThings(1, 0));
        kit.putShape(0, 0, 0);
        Tank tank = kit.tank(1, -5, 0);
        kit.hold(tank, 127, 0, 90, false);
        double before = tank.vx;
        for (int i = 0; i < 40 && tank.health == 60; i++) {
            before = tank.vx;
            kit.ticks(1);
        }
        assertThat(tank.vx).isCloseTo(11 + (before - 11) * kit.kept() - 10, within(1e-9));
        kit.ticks(20);
        assertThat(tank.health).isCloseTo(57, within(1e-9));
        assertThat(kit.world.shapes.health[0]).isCloseTo(10 - 5, within(1e-9));
    }

    @Test
    void aDestroyedShapeGivesExpAndComesBackElsewhere() {
        SimKit kit = new SimKit(1, SimKit.withThings(1, 0));
        kit.putShape(0, 0, 10);
        int serial = kit.world.shapes.serial[0];
        Tank tank = kit.tank(1, 0, 0);
        kit.hold(tank, 0, 0, 0, true);
        boolean destroyed = false;
        for (int i = 0; i < 60 && !destroyed; i++) {
            kit.ticks(1);
            destroyed = kit.world.events.shapeDestroyed.size() > 0;
        }
        assertThat(destroyed).isTrue();
        assertThat(kit.world.events.shapeDestroyedBy.get(0)).isEqualTo(1);
        assertThat(tank.shapes).isEqualTo(1);
        assertThat(tank.exp).isCloseTo(10, within(1e-9));
        assertThat(kit.world.shapes.serial[0]).isNotEqualTo(serial).isNotZero();
        assertThat(kit.world.shapes.health[0]).isEqualTo(10);
        assertThat(Math.hypot(kit.world.shapes.x[0] - tank.x, kit.world.shapes.z[0] - tank.z)).isGreaterThanOrEqualTo(15);
    }

    @Test
    void aBulletCollectsAGemForItsShooterAndFliesOn() {
        SimKit kit = new SimKit(1, SimKit.withThings(0, 1));
        kit.putGem(0, 0, 10);
        Tank tank = kit.tank(1, 0, 0);
        fireOnce(kit, tank, 0);
        kit.ticks(20);

        assertThat(tank.gems).isEqualTo(1);
        assertThat(kit.world.gems.isThere(0)).isFalse();
        assertThat(kit.world.gems.backAtTick[0] - kit.world.tick).isBetween(150L, 400L);
        assertThat(kit.world.bullets.size()).isEqualTo(1);
    }

    @Test
    void aBotTakesNoGem() {
        SimKit kit = new SimKit(1, SimKit.withThings(0, 1));
        kit.putGem(0, 0, 10);
        Tank bot = kit.tank(1, 0, 0, true, new double[Stat.values().length]);
        fireOnce(kit, bot, 0);
        kit.ticks(20);
        kit.place(bot, 0, 10);
        kit.ticks(5);

        assertThat(bot.gems).isZero();
        assertThat(kit.world.gems.isThere(0)).isTrue();
    }

    @Test
    void aKillPaysAQuarterOfTheVictimsExpPlus10() {
        SimKit kit = new SimKit(1, false);
        Tank killer = kit.tank(1, 0, 0);
        Tank victim = kit.tank(2, 0, 15);
        victim.exp = 30;
        kit.ticks(1);
        assertThat(victim.level).isEqualTo(kit.world.battle.getLevels().levelFor(30));
        kit.wound(victim, 5);
        double expBefore = killer.exp;
        fireOnce(kit, killer, 0);
        List<EndedLife> ended = runAndCollectEndedLives(kit, 40);

        assertThat(victim.alive).isFalse();
        assertThat(killer.kills).isEqualTo(1);
        assertThat(killer.exp - expBefore).isCloseTo(0.25 * (30 + 10), within(1e-9));
        assertThat(ended).hasSize(1);
        EndedLife life = ended.get(0);
        assertThat(life.getReason()).isEqualTo(EndReason.KILLED);
        assertThat(life.getKillerKind()).isEqualTo(Codes.KILLER_TANK);
        assertThat(life.getKillerTankId()).isEqualTo(1);
        assertThat(life.getKillerAccountId()).isEqualTo(killer.accountId());
        assertThat(life.getScore()).isEqualTo(30);
    }

    @Test
    void aBotKillPaysHalfAndCountsAsBotKill() {
        SimKit kit = new SimKit(1, false);
        Tank killer = kit.tank(1, 0, 0);
        Tank bot = kit.tank(2, 0, 15, true, new double[Stat.values().length]);
        kit.wound(bot, 5);
        double expBefore = killer.exp;
        fireOnce(kit, killer, 0);
        kit.ticks(40);

        assertThat(bot.alive).isFalse();
        assertThat(killer.botKills).isEqualTo(1);
        assertThat(killer.kills).isZero();
        assertThat(killer.exp - expBefore).isCloseTo(0.25 * 10 * 0.5, within(1e-9));
    }

    @Test
    void theBulletOfALifeThatEndedKillsWithoutPayingTheNextLife() {
        SimKit kit = new SimKit(1, false);
        Tank shooter = kit.tank(1, 0, 0);
        Tank victim = kit.tank(2, 0, 25);
        kit.wound(victim, 5);
        fireOnce(kit, shooter, 0);
        kit.sim.lives().end(shooter, EndReason.LEFT, Codes.KILLER_NONE, null);
        kit.sim.lives().start(shooter, 1);
        kit.place(shooter, 50, 50);
        double expBefore = shooter.exp;
        List<EndedLife> ended = runAndCollectEndedLives(kit, 40);

        assertThat(victim.alive).isFalse();
        assertThat(shooter.kills).isZero();
        assertThat(shooter.exp).isEqualTo(expBefore);
        assertThat(ended).extracting(EndedLife::getKillerTankId).containsExactly(1);
    }

    @Test
    void aProtectedTankStopsBulletsWithoutDamage() {
        SimKit kit = new SimKit(1, false);
        Tank shooter = kit.tank(1, 0, 0);
        Tank target = kit.tank(2, 0, 15);
        fireOnce(kit, shooter, 0);
        kit.ticks(40);

        assertThat(target.protectedNow).isTrue();
        assertThat(target.health).isEqualTo(60);
        assertThat(target.vz).isZero();
        assertThat(kit.world.bullets.size()).isZero();
    }

    @Test
    void dronesComeOneByOneAndHitWithTheOwnersCurrentDamage() {
        SimKit kit = new SimKit(1, false);
        Tank owner = kit.tank(1, 0, 0);
        kit.becomeClass(owner, "Soultaker", 30);
        kit.unprotect(owner);
        double ring = 9 * owner.scale * owner.scale;
        Tank target = kit.tank(2, 0, ring + 1.2);
        kit.unprotect(target);
        double period = owner.reloadPeriod();
        assertThat(period).isCloseTo(2.5, within(1e-9));
        kit.ticks(49);
        assertThat(owner.drones.aliveMask).isZero();
        kit.ticks(1);
        assertThat(owner.drones.aliveMask).isEqualTo(1);
        assertThat(target.health).isCloseTo(60 - owner.stat(Stat.BULLET_DAMAGE), within(1e-9));
        assertThat(owner.drones.used[0]).isCloseTo(3, within(1e-9));
        kit.ticks(50);
        assertThat(owner.drones.aliveMask).isEqualTo(3);
        assertThat(target.health).isCloseTo(60 - owner.stat(Stat.BULLET_DAMAGE), within(1e-9));
    }

    @Test
    void aDestroyedDroneComesBackOneReloadLater() {
        SimKit kit = new SimKit(1, false);
        Tank owner = kit.tank(1, 0, 0);
        kit.becomeClass(owner, "Soultaker", 30);
        kit.ticks(50);
        assertThat(owner.drones.aliveMask).isEqualTo(1);
        owner.drones.used[0] = owner.drones.penetration[0];
        owner.drones.aliveMask = 0;
        owner.drones.awayMask = 1;
        owner.drones.comeBackIn[0] = owner.reloadPeriod();
        kit.ticks(49);
        assertThat(owner.drones.isAlive(0)).isFalse();
        kit.ticks(1);
        assertThat(owner.drones.isAlive(0)).isTrue();
        assertThat(owner.drones.used[0]).isZero();
    }

    private static void fireOnce(SimKit kit, Tank tank, double aimDegrees) {
        kit.hold(tank, 0, 0, aimDegrees, true);
        kit.ticks(1);
        kit.release(tank);
    }

    private static List<Integer> runAndCollectBulletEnds(SimKit kit, int ticks) {
        List<Integer> ends = new ArrayList<>();
        for (int i = 0; i < ticks; i++) {
            kit.ticks(1);
            for (int e = 0; e < kit.world.events.bulletEndId.size(); e++) {
                ends.add(kit.world.events.bulletEndId.get(e));
            }
        }
        return ends;
    }

    private static List<EndedLife> runAndCollectEndedLives(SimKit kit, int ticks) {
        List<EndedLife> ended = new ArrayList<>();
        for (int i = 0; i < ticks; i++) {
            kit.ticks(1);
            ended.addAll(kit.world.events.endedLives);
        }
        return ended;
    }
}
