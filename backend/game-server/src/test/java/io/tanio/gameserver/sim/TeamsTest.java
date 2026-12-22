package io.tanio.gameserver.sim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.data.Stat;
import io.tanio.game.protocol.Codes;
import io.tanio.game.result.EndReason;
import io.tanio.gameserver.world.Bullets;
import io.tanio.gameserver.world.EndedLife;
import io.tanio.gameserver.world.Gems;
import io.tanio.gameserver.world.Shapes;
import io.tanio.gameserver.world.Tank;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 2 Teams in the simulation (game-modes.md §6, D142): no friendly fire, bodies of teammates only push, the bases end shots at their
 * border, hurt enemies and heal the own team, and every life starts in the own base. Blue's base is (−200, −200) … (−140, −140),
 * Red's is (140, 140) … (200, 200).
 */
class TeamsTest {

    private static final int BLUE = Codes.TEAM_BLUE;
    private static final int RED = Codes.TEAM_RED;
    private static final ModeRules.Teams TEAMS = SimKit.DATA.mode(Mode.TEAMS2).getTeams();

    @Test
    void aBulletFliesThroughATeammateAndHitsTheEnemyBehind() {
        SimKit kit = emptyMap();
        Tank shooter = kit.teamTank(1, BLUE, 0, 0);
        Tank mate = kit.teamTank(2, BLUE, 0, 15);
        Tank enemy = kit.teamTank(3, RED, 0, 30);
        kit.unprotect(mate, enemy);
        fireOnce(kit, shooter, 0);
        kit.ticks(80);

        assertThat(mate.health).isEqualTo(60);
        assertThat(mate.vz).isZero();
        assertThat(enemy.health).isCloseTo(53, within(1e-9));
    }

    @Test
    void bulletsOfTeammatesFlyThroughEachOther() {
        SimKit kit = emptyMap();
        Tank a = kit.teamTank(1, BLUE, 0, -8);
        Tank b = kit.teamTank(2, BLUE, 0, 8);
        kit.unprotect(a, b);
        kit.hold(a, 0, 0, 0, true);
        kit.hold(b, 0, 0, 180, true);
        kit.ticks(1);
        kit.release(a);
        kit.release(b);
        kit.ticks(40);

        Bullets bullets = kit.world.bullets;
        assertThat(bullets.size()).as("both still fly, past each other and past the other tank").isEqualTo(2);
        for (int slot = 0; slot < 2; slot++) {
            assertThat(bullets.z[slot] * (bullets.ownerId[slot] == a.id ? 1 : -1)).isGreaterThan(8 + a.radius);
        }
        assertThat(a.health).isEqualTo(60);
        assertThat(b.health).isEqualTo(60);
    }

    @Test
    void teammatesPushEachOtherWithoutDamage() {
        SimKit kit = emptyMap();
        Tank a = kit.teamTank(1, BLUE, -6, 0);
        Tank b = kit.teamTank(2, BLUE, 6, 0);
        kit.unprotect(a, b);
        kit.hold(a, 127, 0, 90, false);
        kit.hold(b, -127, 0, 270, false);
        boolean pushed = false;
        for (int i = 0; i < 60; i++) {
            double before = a.vx;
            kit.ticks(1);
            pushed |= a.vx < 11 + (before - 11) * kit.kept() - 2.9;
        }

        assertThat(pushed).isTrue();
        assertThat(a.health).isEqualTo(60);
        assertThat(b.health).isEqualTo(60);
    }

    @Test
    void dronesDontHitTeammates() {
        SimKit kit = emptyMap();
        Tank owner = kit.teamTank(1, BLUE, 0, 0);
        kit.becomeClass(owner, "Soultaker", 30);
        kit.unprotect(owner);
        double ring = 9 * owner.scale * owner.scale;
        Tank mate = kit.teamTank(2, BLUE, 0, ring + 1.2);
        kit.unprotect(mate);
        kit.ticks(100);

        assertThat(owner.drones.aliveMask).isEqualTo(3);
        assertThat(mate.health).isEqualTo(60);
        assertThat(owner.drones.used[0]).isZero();
    }

    @Test
    void aBulletEndsAtTheBorderOfABaseFromOutside() {
        SimKit kit = emptyMap();
        Tank shooter = kit.teamTank(1, RED, -125, -160);
        Tank target = kit.teamTank(2, BLUE, -150, -160);
        kit.unprotect(target);
        fireOnce(kit, shooter, 270);
        List<int[]> ends = bulletEnds(kit, 40);

        assertThat(ends).hasSize(1);
        assertThat(ends.get(0)[0]).as("x where it ended: the border at −140, give or take one tick of flight").isBetween(-141, -130);
        assertThat(target.health).isEqualTo(60);
        assertThat(target.vx).isZero();
    }

    @Test
    void aBulletEndsAtTheBorderOfABaseFromInside() {
        SimKit kit = emptyMap();
        Tank shooter = kit.teamTank(1, BLUE, -150, -160);
        Tank target = kit.teamTank(2, RED, -125, -160);
        kit.unprotect(target);
        fireOnce(kit, shooter, 90);
        List<int[]> ends = bulletEnds(kit, 40);

        assertThat(ends).hasSize(1);
        assertThat(target.health).isEqualTo(60);
    }

    @Test
    void aShotWhoseMuzzleReachesOverTheBorderEndsAtOnce() {
        SimKit kit = emptyMap();
        Tank inside = kit.teamTank(1, BLUE, -141, -160); // the muzzle of a Basic is 1.75 u ahead: outside the base
        Tank outsideTarget = kit.teamTank(2, RED, -125, -160);
        Tank outside = kit.teamTank(3, RED, -138.6, -175); // its muzzle is inside
        Tank insideTarget = kit.teamTank(4, BLUE, -155, -175);
        kit.unprotect(outsideTarget, insideTarget);
        kit.hold(inside, 0, 0, 90, true);
        kit.hold(outside, 0, 0, 270, true);
        kit.ticks(1);
        kit.release(inside);
        kit.release(outside);

        assertThat(kit.world.events.volleyTank.size()).isEqualTo(2);
        assertThat(kit.world.events.bulletEndId.size()).as("both end in the tick they were fired").isEqualTo(2);
        bulletEnds(kit, 60);
        assertThat(outsideTarget.health).isEqualTo(60);
        assertThat(insideTarget.health).isEqualTo(60);
    }

    @Test
    void noDroneIsEverInsideABaseThatItsTankIsOutOf() {
        SimKit kit = emptyMap();
        Tank owner = kit.teamTank(1, RED, -170, -150);
        kit.becomeClass(owner, "Soultaker", 30);
        kit.unprotect(owner);
        double ring = 9 * owner.scale * owner.scale;
        kit.place(owner, -170, -140 + ring / 2); // the lower half of the ring reaches into Blue's base
        ModeRules.Base blue = TEAMS.base(BLUE);
        for (int i = 0; i < 300; i++) {
            kit.ticks(1);
            for (int place = 0; place < owner.drones.places; place++) {
                if (owner.drones.isAlive(place)) {
                    assertThat(blue.contains(owner.drones.x[place], owner.drones.z[place])).as("drone %s at tick %s", place, i).isFalse();
                }
            }
        }
        assertThat(owner.drones.aliveMask).as("the places outside work").isNotZero();
    }

    @Test
    void aDroneEndsAtTheBorderOfABaseAndComesBack() {
        SimKit kit = emptyMap();
        Tank owner = kit.teamTank(1, RED, -132, -160);
        kit.becomeClass(owner, "Soultaker", 30);
        kit.unprotect(owner);
        kit.hold(owner, 0, 0, 270, true);
        boolean ended = false;
        double deepest = 0;
        int before = owner.drones.aliveMask;
        for (int i = 0; i < 200 && !ended; i++) {
            kit.ticks(1);
            int now = owner.drones.aliveMask;
            ended = (before & ~now) != 0;
            before = now;
            for (int place = 0; place < owner.drones.places; place++) {
                if (owner.drones.isAlive(place)) {
                    deepest = Math.min(deepest, owner.drones.x[place] + 140);
                }
            }
        }

        assertThat(ended).as("a drone sent toward the base ends at its border").isTrue();
        assertThat(deepest).as("no drone is ever seen inside").isGreaterThanOrEqualTo(0);
        assertThat(owner.drones.awayMask).isNotZero();
    }

    @Test
    void theBorderTestFindsCornersAndKeepsMovesOnOneSide() {
        ModeRules.Base blue = TEAMS.base(BLUE);

        assertThat(BaseSystem.crosses(blue, -130, -150, -150, -130)).as("through the corner at (−140, −140)").isTrue();
        assertThat(BaseSystem.crosses(blue, -130, -150, -150, -129)).as("past the corner, outside").isFalse();
        assertThat(BaseSystem.crosses(blue, -170, -170, -150, -160)).as("inside to inside").isFalse();
        assertThat(BaseSystem.crosses(blue, -170, -170, -130, -170)).as("inside to outside").isTrue();
        assertThat(BaseSystem.crosses(blue, -130, -170, -130, -150)).as("along the outside").isFalse();
        assertThat(BaseSystem.crosses(blue, -250, -170, -100, -170)).as("through the whole base").isTrue();
    }

    @Test
    void anEnemyInABaseLosesAQuarterOfItsMaxHealthPerSecondAndDiesWithoutAKiller() {
        SimKit kit = emptyMap();
        Tank owner = kit.teamTank(1, BLUE, -100, -100);
        Tank intruder = kit.teamTank(2, RED, -170, -170);
        kit.unprotect(intruder);
        double ownerExp = owner.exp;
        kit.ticks(20);
        assertThat(intruder.health).isCloseTo(60 * (1 - TEAMS.getBaseDamagePerSecond()), within(1e-6));

        List<EndedLife> ended = new ArrayList<>();
        List<Integer> killerKinds = new ArrayList<>();
        for (int i = 0; i < 80 && intruder.alive; i++) {
            kit.ticks(1);
            ended.addAll(kit.world.events.endedLives);
            for (int e = 0; e < kit.world.events.deathKillerKind.size(); e++) {
                killerKinds.add(kit.world.events.deathKillerKind.get(e));
            }
        }

        assertThat(intruder.alive).isFalse();
        assertThat(kit.world.tick).as("dead after 4 s").isBetween(79L, 82L);
        assertThat(ended).hasSize(1);
        EndedLife life = ended.get(0);
        assertThat(life.getReason()).isEqualTo(EndReason.KILLED);
        assertThat(life.getKillerKind()).isEqualTo(Codes.KILLER_BASE);
        assertThat(life.getKillerTankId()).isZero();
        assertThat(life.getKillerAccountId()).isZero();
        assertThat(killerKinds).containsExactly(Codes.KILLER_BASE);
        assertThat(owner.kills).isZero();
        assertThat(owner.exp).isEqualTo(ownerExp);
    }

    @Test
    void aProtectedEnemyInABaseIsNotHurt() {
        SimKit kit = emptyMap();
        Tank intruder = kit.teamTank(2, RED, -170, -170);
        assertThat(intruder.protectedNow).isTrue();
        kit.ticks(20);

        assertThat(intruder.health).isEqualTo(60);
    }

    @Test
    void aTankInItsOwnBaseHeals() {
        SimKit kit = emptyMap();
        Tank tank = kit.teamTank(1, BLUE, -170, -170);
        kit.wound(tank, 30);
        kit.ticks(20);

        assertThat(tank.health).isCloseTo(30 + 60 * TEAMS.getBaseHealPerSecond(), within(1e-6));
        kit.ticks(200);
        assertThat(tank.health).isEqualTo(60);
    }

    @Test
    void everyLifeStartsInTheOwnBase() {
        SimKit kit = new SimKit(7, SimKit.DATA.mode(Mode.TEAMS2));
        for (int i = 1; i <= 20; i++) {
            int team = i % 2 == 0 ? BLUE : RED;
            Tank tank = kit.spawned(i, team, false, new double[Stat.values().length]);
            ModeRules.Base base = TEAMS.base(team);

            assertThat(tank.x - tank.radius).isGreaterThanOrEqualTo(base.getMinX());
            assertThat(tank.x + tank.radius).isLessThanOrEqualTo(base.getMaxX());
            assertThat(tank.z - tank.radius).isGreaterThanOrEqualTo(base.getMinZ());
            assertThat(tank.z + tank.radius).isLessThanOrEqualTo(base.getMaxZ());
        }
    }

    @Test
    void shapesAndGemsStayOutOfTheBases() {
        SimKit kit = new SimKit(7, SimKit.DATA.mode(Mode.TEAMS2));
        Shapes shapes = kit.world.shapes;
        Gems gems = kit.world.gems;
        assertThat(shapes.count()).isEqualTo(380);
        assertThat(gems.count()).isEqualTo(12);
        for (ModeRules.Base base : TEAMS.getBases()) {
            for (int s = 0; s < shapes.count(); s++) {
                assertThat(touches(base, shapes.x[s], shapes.z[s], shapes.halfSize(s))).as("shape %d", s).isFalse();
            }
            for (int g = 0; g < gems.count(); g++) {
                assertThat(base.contains(gems.x[g], gems.z[g])).as("gem %d", g).isFalse();
            }
        }
    }

    private static SimKit emptyMap() {
        return new SimKit(1, SimKit.teamsWithThings(0, 0));
    }

    private static boolean touches(ModeRules.Base base, double x, double z, double half) {
        return x + half >= base.getMinX() && x - half <= base.getMaxX() && z + half >= base.getMinZ() && z - half <= base.getMaxZ();
    }

    private static void fireOnce(SimKit kit, Tank tank, double aimDegrees) {
        kit.hold(tank, 0, 0, aimDegrees, true);
        kit.ticks(1);
        kit.release(tank);
    }

    /** The places {x, z} where bullets ended. */
    private static List<int[]> bulletEnds(SimKit kit, int ticks) {
        List<int[]> ends = new ArrayList<>();
        for (int i = 0; i < ticks; i++) {
            kit.ticks(1);
            for (int e = 0; e < kit.world.events.bulletEndId.size(); e++) {
                ends.add(new int[] {kit.world.events.bulletEndX.get(e), kit.world.events.bulletEndZ.get(e)});
            }
        }
        return ends;
    }
}
