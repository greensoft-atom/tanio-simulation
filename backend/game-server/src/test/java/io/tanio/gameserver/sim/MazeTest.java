package io.tanio.gameserver.sim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.tanio.game.data.Mode;
import io.tanio.game.data.Stat;
import io.tanio.gameserver.world.Gems;
import io.tanio.gameserver.world.Shapes;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.Walls;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Maze in the simulation (game-modes.md §11, D177; movement-and-physics.md §10 rule 19): tanks are pushed out of walls, shots end
 * at them, nothing is placed on them. The wall used here: x from −40 to −20, z from −20 to 20 (column 6 of rows 7 and 8); the
 * middle of the map, from x −20 to 20, is open, and so is x −60 … −40 behind the wall.
 */
class MazeTest {

    private final SimKit kit = new SimKit(1, SimKit.mazeWithThings(0, 0));
    private final Walls walls = kit.world.walls;

    @Test
    void aTankThatDrivesIntoAWallStopsAtItAndSlidesAlongIt() {
        Tank tank = kit.tank(1, 0, 0);
        kit.hold(tank, -127, 0, 270, false);
        for (int i = 0; i < 80; i++) {
            kit.ticks(1);
            assertThat(tank.x).as("tick %s", i).isGreaterThanOrEqualTo(-20 + tank.radius - 1e-9);
        }
        assertThat(tank.x).isCloseTo(-20 + tank.radius, within(1e-9));
        assertThat(tank.vx).as("no speed into the wall").isZero();

        kit.hold(tank, -127, -127, 225, false);
        kit.ticks(20);
        assertThat(tank.x).isCloseTo(-20 + tank.radius, within(1e-9));
        assertThat(tank.z).as("along the wall, downward").isLessThan(-2);
        assertThat(tank.vz).isNegative();
    }

    @Test
    void aStraightWallOfSeveralCellsHasNoCornersAtItsJoins() {
        Tank tank = kit.tank(1, -19, -5); // against the wall face x = −20; its two cells meet at z = 0
        kit.hold(tank, -127, 127, 315, false);
        for (int i = 0; i < 40; i++) {
            kit.ticks(1);
            assertThat(tank.x).as("up and to the left, tick %s", i).isCloseTo(-19, within(1e-9));
            assertThat(tank.vx).isZero();
        }
        assertThat(tank.z).as("over the join").isGreaterThan(1);
        kit.hold(tank, -127, -127, 225, false);
        for (int i = 0; i < 40; i++) {
            kit.ticks(1);
            assertThat(tank.x).as("down and to the left, tick %s", i).isCloseTo(-19, within(1e-9));
        }

        kit.place(tank, -19, -0.05);
        kit.hold(tank, -127, 0, 270, false);
        for (int i = 0; i < 30; i++) {
            kit.ticks(1);
            assertThat(tank.z).as("pressed into the join, it doesn't creep: tick %s", i).isCloseTo(-0.05, within(1e-9));
            assertThat(tank.vz).isZero();
        }

        kit.place(tank, -97, 41); // on the top of row 6, whose cells 2 and 3 meet at x = −100
        kit.hold(tank, -127, -127, 225, false);
        for (int i = 0; i < 40; i++) {
            kit.ticks(1);
            assertThat(tank.z).as("to the left along the top, tick %s", i).isCloseTo(41, within(1e-9));
            assertThat(tank.vz).isZero();
        }
        assertThat(tank.x).isLessThan(-101);
    }

    @Test
    void aTankInsideAWallBlockLeavesThroughAnOpenSideOrGoesBack() {
        Tank tank = kit.tank(1, -110, 30); // row 6, column 2: walls left and right, open above and below
        kit.ticks(1);
        assertThat(tank.x).isCloseTo(-110, within(1e-9));
        assertThat(tank.z).as("10 u to the top and to the bottom: the bottom first").isCloseTo(20 - tank.radius, within(1e-9));
        assertThat(walls.touchesCircle(tank.x, tank.z, tank.radius)).isFalse();

        List<String> rows = new ArrayList<>();
        for (int row = 0; row < 16; row++) {
            rows.add(row >= 7 && row <= 9 ? ".......###......" : "................");
        }
        SimKit block = new SimKit(1, SimKit.mazeOf(rows));
        Tank inside = block.tank(1, 0, 0);
        inside.prevX = -30; // where its move started
        inside.prevZ = 5;
        inside.x = 10; // the middle cell of the 3 × 3 block: walls on all four sides
        inside.z = -10;
        inside.vx = 50;
        block.sim.motion().pushOutOfWalls(inside);
        assertThat(new double[] {inside.x, inside.z, inside.vx, inside.vz}).containsExactly(-30, 5, 0, 0);
    }

    @Test
    void aTankInsideAWallLeavesThroughTheNearestSide() {
        Tank tank = kit.tank(1, -22, 10); // it can't get there by moving (at most about 1.1 u per tick)
        kit.ticks(1);
        assertThat(tank.x).isCloseTo(-20 + tank.radius, within(1e-9));
        assertThat(tank.z).isCloseTo(10, within(1e-9));
        assertThat(walls.touchesCircle(tank.x, tank.z, tank.radius)).isFalse();
    }

    @Test
    void aBulletEndsAtAWallAndDoesntHitTheTankBehindIt() {
        Tank shooter = kit.tank(1, 0, 0);
        Tank behind = kit.tank(2, -50, 0);
        kit.unprotect(behind);
        kit.hold(shooter, 0, 0, 270, true);
        kit.ticks(1);
        kit.release(shooter);
        int ended = -1;
        for (int i = 0; i < 60 && ended < 0; i++) {
            kit.ticks(1);
            if (kit.world.events.bulletEndId.size() > 0) {
                ended = kit.world.events.bulletEndX.get(0);
            }
        }
        assertThat(ended).as("x where it ended: the wall at −20, give or take one tick of flight").isBetween(-23, -19);
        kit.ticks(60);
        assertThat(behind.health).isEqualTo(behind.maxHealth);
        assertThat(kit.world.bullets.size()).isZero();
    }

    @Test
    void aShotWhoseMuzzleIsInAWallEndsAtOnce() {
        Tank tank = kit.tank(1, -20 + 1, 0); // against the wall: the muzzle of a Basic is 1.75 u ahead, inside it
        kit.hold(tank, 0, 0, 270, true);
        kit.ticks(1);
        assertThat(kit.world.events.volleyTank.size()).isEqualTo(1);
        assertThat(kit.world.events.bulletEndId.size()).as("in the tick it was fired").isEqualTo(1);
    }

    @Test
    void noDroneIsEverInsideAWallAndOneSentIntoItComesBack() {
        Tank owner = kit.tank(1, -5, 0);
        kit.becomeClass(owner, "Soultaker", 30);
        kit.unprotect(owner);
        kit.hold(owner, 0, 0, 270, true); // 22.5 × scale (0.82) u ahead: inside the wall
        boolean ended = false;
        int before = 0;
        for (int i = 0; i < 300; i++) {
            kit.ticks(1);
            int now = owner.drones.aliveMask;
            ended |= (before & ~now) != 0;
            before = now;
            for (int place = 0; place < owner.drones.places; place++) {
                if (owner.drones.isAlive(place)) {
                    double x = owner.drones.x[place];
                    double z = owner.drones.z[place];
                    assertThat(walls.isWall(walls.colOf(x), walls.rowOf(z))).as("drone %s at tick %s", place, i).isFalse();
                }
            }
        }
        assertThat(ended).as("a drone sent into the wall ends there").isTrue();
        assertThat(owner.drones.awayMask | owner.drones.aliveMask).isNotZero();
    }

    @Test
    void shapesGemsAndTanksAreNeverPlacedOnAWall() {
        SimKit full = new SimKit(7, SimKit.DATA.mode(Mode.MAZE));
        Shapes shapes = full.world.shapes;
        Gems gems = full.world.gems;
        assertThat(shapes.count()).isEqualTo(150);
        assertThat(gems.count()).isEqualTo(8);
        Walls w = full.world.walls;
        for (int s = 0; s < shapes.count(); s++) {
            assertThat(w.touchesSquare(shapes.x[s], shapes.z[s], shapes.halfSize(s))).as("shape %s", s).isFalse();
        }
        for (int g = 0; g < gems.count(); g++) {
            assertThat(w.touchesSquare(gems.x[g], gems.z[g], 1)).as("gem %s", g).isFalse();
        }
        for (int i = 1; i <= 16; i++) {
            Tank tank = full.spawned(i, 0, false, new double[Stat.values().length]);
            assertThat(w.touchesCircle(tank.x, tank.z, tank.radius + 5)).as("tank %s keeps freeDistance to the walls", i).isFalse();
        }
        Tank again = full.world.tank(1);
        for (int i = 0; i < 300; i++) {
            full.sim.lives().start(again, 1);
            assertThat(w.touchesCircle(again.x, again.z, again.radius + 5)).as("life %s", i).isFalse();
        }
    }
}
