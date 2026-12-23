package io.tanio.gameserver.sim;

import static io.tanio.gameserver.world.SpatialGrid.BULLET;
import static io.tanio.gameserver.world.SpatialGrid.DRONE;
import static io.tanio.gameserver.world.SpatialGrid.GEM;
import static io.tanio.gameserver.world.SpatialGrid.REACH;
import static io.tanio.gameserver.world.SpatialGrid.SHAPE;
import static io.tanio.gameserver.world.SpatialGrid.TANK;

import io.tanio.gameserver.mode.GameMode;
import io.tanio.gameserver.world.Bullets;
import io.tanio.gameserver.world.ContactSet;
import io.tanio.gameserver.world.DroneSwarm;
import io.tanio.gameserver.world.IntList;
import io.tanio.gameserver.world.SpatialGrid;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.Arrays;

/**
 * Step 6 of the tick: which things start to touch (movement-and-physics.md §4, §10 rules 3 and 4). Everything is a trigger:
 * things pass through each other, and only the start of a contact does something. A pair that touched in the last tick and
 * touches again is no new contact.
 *
 * <p>The new contacts come out in the order of damage (realtime-and-rooms.md §5.3): bullets by id, then drones (tank and place),
 * then the bodies of the tanks; the contacts of one thing in the order it reached them. Each pair is found once: a bullet
 * finds tanks, shapes, gems, drones and bullets with a higher slot; a drone finds tanks, shapes, gems and drones after it; a
 * tank finds shapes, gems and tanks with a higher id.
 */
public final class CollisionSystem {

    private final World world;
    private final GameMode mode;
    private final double gemHalf;

    /** The new contacts of this tick: grid refs of both sides, the first side is the one that hits. */
    public final IntList contactA = new IntList(256);
    public final IntList contactB = new IntList(256);

    private final IntList candidates = new IntList(64);
    private final IntList found = new IntList(16);
    private double[] foundAt = new double[16];

    public CollisionSystem(World world, GameMode mode) {
        this.world = world;
        this.mode = mode;
        this.gemHalf = world.battle.getGem().getSize() / 2;
    }

    public void step() {
        ContactSet before = world.touchingNow;
        world.touchingNow = world.touchingBefore;
        world.touchingBefore = before;
        world.touchingNow.clear();
        contactA.clear();
        contactB.clear();
        buildGrids();
        Bullets bullets = world.bullets;
        for (int slot = 0; slot < bullets.size(); slot++) {
            if (!bullets.ended[slot]) { // ended at a base border or a wall (BaseSystem)
                bullet(slot);
            }
        }
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (tank.alive && tank.drones.aliveMask != 0) {
                for (int place = 0; place < tank.drones.places; place++) {
                    if (tank.drones.isAlive(place)) {
                        drone(tank, place);
                    }
                }
            }
        }
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (tank.alive) {
                body(tank);
            }
        }
    }

    private void buildGrids() {
        SpatialGrid moving = world.movingGrid;
        moving.clear();
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (!tank.alive) {
                continue;
            }
            moving.add(SpatialGrid.ref(TANK, tank.id), tank.x, tank.z);
            DroneSwarm drones = tank.drones;
            for (int place = 0; place < drones.places; place++) {
                if (drones.isAlive(place)) {
                    moving.add(SpatialGrid.ref(DRONE, droneIndex(tank.id, place)), drones.x[place], drones.z[place]);
                }
            }
        }
        Bullets bullets = world.bullets;
        for (int slot = 0; slot < bullets.size(); slot++) {
            moving.add(SpatialGrid.ref(BULLET, slot), bullets.x[slot], bullets.z[slot]);
        }
        world.refreshStaticGrid();
    }

    static int droneIndex(int tankId, int place) {
        return tankId << 4 | place;
    }

    private void bullet(int slot) {
        Bullets b = world.bullets;
        double x0 = b.prevX[slot];
        double z0 = b.prevZ[slot];
        double x1 = b.x[slot];
        double z1 = b.z[slot];
        double r = b.radius[slot];
        int owner = b.ownerId[slot];
        collectCandidates(x0, z0, x1, z1, r);
        found.clear();
        for (int c = 0; c < candidates.size(); c++) {
            int ref = candidates.get(c);
            int index = SpatialGrid.index(ref);
            double at = Sweep.MISS;
            int serial = 0;
            switch (SpatialGrid.kind(ref)) {
                case TANK: {
                    Tank tank = world.tanks[index];
                    if (index != owner && mode.enemies(owner, index)) {
                        at = Sweep.circles(x0, z0, x1, z1, tank.prevX, tank.prevZ, tank.x, tank.z, r + tank.radius);
                        serial = tank.serial;
                    }
                    break;
                }
                case BULLET:
                    if (index > slot && b.ownerId[index] != owner && mode.enemies(owner, b.ownerId[index])) {
                        at = Sweep.circles(x0, z0, x1, z1, b.prevX[index], b.prevZ[index], b.x[index], b.z[index], r + b.radius[index]);
                        serial = b.serial[index];
                    }
                    break;
                case DRONE: {
                    int droneOwner = index >> 4;
                    if (droneOwner != owner && mode.enemies(owner, droneOwner)) {
                        at = droneSweep(x0, z0, x1, z1, r, index);
                        serial = world.tanks[droneOwner].drones.serial[index & 15];
                    }
                    break;
                }
                case SHAPE:
                    at = Sweep.circleBox(x0, z0, x1, z1, r, world.shapes.x[index], world.shapes.z[index], world.shapes.halfSize(index));
                    serial = world.shapes.serial[index];
                    break;
                case GEM:
                    at = Sweep.circleBox(x0, z0, x1, z1, r, world.gems.x[index], world.gems.z[index], gemHalf);
                    serial = world.gems.serial[index];
                    break;
                default:
                    break;
            }
            keepIfNew(b.serial[slot], serial, ref, at);
        }
        addFound(SpatialGrid.ref(BULLET, slot));
    }

    private void drone(Tank tank, int place) {
        DroneSwarm d = tank.drones;
        double x0 = d.prevX[place];
        double z0 = d.prevZ[place];
        double x1 = d.x[place];
        double z1 = d.z[place];
        double r = d.radiusAtScale1 * tank.scale;
        int me = droneIndex(tank.id, place);
        collectCandidates(x0, z0, x1, z1, r);
        found.clear();
        for (int c = 0; c < candidates.size(); c++) {
            int ref = candidates.get(c);
            int index = SpatialGrid.index(ref);
            double at = Sweep.MISS;
            int serial = 0;
            switch (SpatialGrid.kind(ref)) {
                case TANK: {
                    Tank other = world.tanks[index];
                    if (index != tank.id && mode.enemies(tank.id, index)) {
                        at = Sweep.circles(x0, z0, x1, z1, other.prevX, other.prevZ, other.x, other.z, r + other.radius);
                        serial = other.serial;
                    }
                    break;
                }
                case DRONE: {
                    int otherOwner = index >> 4;
                    if (index > me && otherOwner != tank.id && mode.enemies(tank.id, otherOwner)) {
                        at = droneSweep(x0, z0, x1, z1, r, index);
                        serial = world.tanks[otherOwner].drones.serial[index & 15];
                    }
                    break;
                }
                case SHAPE:
                    at = Sweep.circleBox(x0, z0, x1, z1, r, world.shapes.x[index], world.shapes.z[index], world.shapes.halfSize(index));
                    serial = world.shapes.serial[index];
                    break;
                case GEM:
                    at = Sweep.circleBox(x0, z0, x1, z1, r, world.gems.x[index], world.gems.z[index], gemHalf);
                    serial = world.gems.serial[index];
                    break;
                default:
                    break;
            }
            keepIfNew(d.serial[place], serial, ref, at);
        }
        addFound(SpatialGrid.ref(DRONE, me));
    }

    private void body(Tank tank) {
        double x0 = tank.prevX;
        double z0 = tank.prevZ;
        double r = tank.radius;
        collectCandidates(x0, z0, tank.x, tank.z, r);
        found.clear();
        for (int c = 0; c < candidates.size(); c++) {
            int ref = candidates.get(c);
            int index = SpatialGrid.index(ref);
            double at = Sweep.MISS;
            int serial = 0;
            switch (SpatialGrid.kind(ref)) {
                case TANK: {
                    Tank other = world.tanks[index];
                    if (index > tank.id) { // teammates too: they push each other (DamageSystem)
                        at = Sweep.circles(x0, z0, tank.x, tank.z, other.prevX, other.prevZ, other.x, other.z, r + other.radius);
                        serial = other.serial;
                    }
                    break;
                }
                case SHAPE:
                    at = Sweep.circleBox(x0, z0, tank.x, tank.z, r, world.shapes.x[index], world.shapes.z[index],
                            world.shapes.halfSize(index));
                    serial = world.shapes.serial[index];
                    break;
                case GEM:
                    at = Sweep.circleBox(x0, z0, tank.x, tank.z, r, world.gems.x[index], world.gems.z[index], gemHalf);
                    serial = world.gems.serial[index];
                    break;
                default:
                    break;
            }
            keepIfNew(tank.serial, serial, ref, at);
        }
        addFound(SpatialGrid.ref(TANK, tank.id));
    }

    private double droneSweep(double x0, double z0, double x1, double z1, double r, int droneIndex) {
        Tank owner = world.tanks[droneIndex >> 4];
        DroneSwarm d = owner.drones;
        int place = droneIndex & 15;
        double radii = r + d.radiusAtScale1 * owner.scale;
        return Sweep.circles(x0, z0, x1, z1, d.prevX[place], d.prevZ[place], d.x[place], d.z[place], radii);
    }

    private void collectCandidates(double x0, double z0, double x1, double z1, double r) {
        double minX = Math.min(x0, x1) - r - REACH;
        double minZ = Math.min(z0, z1) - r - REACH;
        double maxX = Math.max(x0, x1) + r + REACH;
        double maxZ = Math.max(z0, z1) + r + REACH;
        candidates.clear();
        world.movingGrid.query(minX, minZ, maxX, maxZ, candidates);
        world.staticGrid.query(minX, minZ, maxX, maxZ, candidates);
    }

    /** Remembers that the pair touches; a pair that didn't touch in the last tick is a new contact at the moment `at`. */
    private void keepIfNew(int serial, int otherSerial, int otherRef, double at) {
        if (at < 0 || otherSerial == 0) {
            return;
        }
        long key = ContactSet.key(serial, otherSerial);
        if (world.touchingNow.add(key) && !world.touchingBefore.contains(key)) {
            if (found.size() == foundAt.length) {
                foundAt = Arrays.copyOf(foundAt, foundAt.length * 2);
            }
            int i = found.size();
            found.add(otherRef);
            while (i > 0 && foundAt[i - 1] > at) {
                found.set(i, found.get(i - 1));
                foundAt[i] = foundAt[i - 1];
                i--;
            }
            found.set(i, otherRef);
            foundAt[i] = at;
        }
    }

    private void addFound(int ref) {
        for (int i = 0; i < found.size(); i++) {
            contactA.add(ref);
            contactB.add(found.get(i));
        }
    }
}
