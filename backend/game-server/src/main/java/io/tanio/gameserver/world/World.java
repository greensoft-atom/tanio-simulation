package io.tanio.gameserver.world;

import io.tanio.game.data.BattleRules;
import io.tanio.game.data.GameData;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.Protocol;
import java.time.Instant;
import java.util.Arrays;
import java.util.SplittableRandom;

/**
 * The state of one room: tanks, bullets, shapes, gems and the grid (realtime-and-rooms.md §5.4). Plain data without a clock or
 * threads of its own: the room sets {@link #now} and runs the systems of {@code sim} on it, so a test can build a world, give
 * it inputs and run ticks. With the same seed and the same inputs it ends in the same state.
 */
public final class World {

    public static final double TICK = Protocol.TICK_SECONDS;
    /** A freed tank id isn't given again for 5 s, so a late message never points to a new tank (game-protocol.md §3.5). */
    static final int ID_REST_TICKS = 5 * Protocol.TICK_RATE;
    private static final int MAX_TANK_ID = 255;

    public final GameData data;
    public final BattleRules battle;
    public final ModeRules rules;
    public final long seed;
    public final SplittableRandom random;

    public long tick;
    /** The time of this tick, set by the room; only for the times of the results. */
    public Instant now = Instant.EPOCH;

    /** By id; index 0 is never used. */
    public final Tank[] tanks = new Tank[MAX_TANK_ID + 1];
    /** The ids of the tanks in the room, sorted, so that every loop over tanks has the same order. */
    public final IntList tankIds = new IntList(32);
    public final Bullets bullets = new Bullets(256);
    public final Shapes shapes;
    public final Gems gems;
    public final Mines mines = new Mines();
    /** The walls of Maze; {@link Walls#NONE} in every other mode. */
    public final Walls walls;
    /** Shapes and gems: built again only when one of them changed. */
    public final SpatialGrid staticGrid;
    public boolean staticGridChanged = true;
    /** The warm-up of a guild match (D174): nothing takes damage (tanks, shapes, from bases), and no equipment is used. */
    public boolean peaceful;
    /** Tanks, bullets and drones: built again every tick. */
    public final SpatialGrid movingGrid;
    public final WorldEvents events = new WorldEvents();
    /** The pairs that touched in the last tick and in this tick; swapped every tick. */
    public ContactSet touchingBefore = new ContactSet(256);
    public ContactSet touchingNow = new ContactSet(256);

    private int lastSerial;
    private int nextBulletId;
    private int lastTankId;
    private final long[] idFreedAt = new long[MAX_TANK_ID + 1];

    public World(GameData data, ModeRules rules, long seed) {
        this.data = data;
        this.battle = data.getBattle();
        this.rules = rules;
        this.seed = seed;
        this.random = new SplittableRandom(seed);
        this.shapes = new Shapes(rules.getShapes());
        this.gems = new Gems(rules.getGems());
        this.walls = Walls.of(rules);
        this.staticGrid = new SpatialGrid(rules.getMapHalfSize(), rules.getShapes() + rules.getGems());
        this.movingGrid = new SpatialGrid(rules.getMapHalfSize(), 1024);
        Arrays.fill(idFreedAt, Long.MIN_VALUE / 2);
    }

    /** Builds the grid of shapes and gems again if one of them changed since the last time. */
    public void refreshStaticGrid() {
        if (!staticGridChanged) {
            return;
        }
        staticGrid.clear();
        for (int s = 0; s < shapes.count(); s++) {
            if (shapes.isThere(s)) {
                staticGrid.add(SpatialGrid.ref(SpatialGrid.SHAPE, s), shapes.x[s], shapes.z[s]);
            }
        }
        for (int g = 0; g < gems.count(); g++) {
            if (gems.isThere(g)) {
                staticGrid.add(SpatialGrid.ref(SpatialGrid.GEM, g), gems.x[g], gems.z[g]);
            }
        }
        staticGridChanged = false;
    }

    /** A new entity serial: never 0, so that 0 can mean "nothing". */
    public int nextSerial() {
        lastSerial++;
        if (lastSerial == 0) {
            lastSerial++;
        }
        return lastSerial;
    }

    /** @return the first of `count` consecutive bullet ids (u16) */
    public int takeBulletIds(int count) {
        int first = nextBulletId;
        nextBulletId = (nextBulletId + count) & 0xFFFF;
        return first;
    }

    public Tank tank(int id) {
        return id > 0 && id <= MAX_TANK_ID ? tanks[id] : null;
    }

    /** @return the next free id after the last one given that rested 5 s, or 0 if there's none */
    public int freeTankId() {
        for (int step = 1; step <= MAX_TANK_ID; step++) {
            int id = (lastTankId + step - 1) % MAX_TANK_ID + 1;
            if (tanks[id] == null && tick - idFreedAt[id] >= ID_REST_TICKS) {
                return id;
            }
        }
        return 0;
    }

    public void addTank(Tank tank) {
        if (tanks[tank.id] != null) {
            throw new IllegalStateException("tank id " + tank.id + " is taken");
        }
        tanks[tank.id] = tank;
        tankIds.addSorted(tank.id);
        lastTankId = tank.id;
        events.joined.add(tank.id);
    }

    public void removeTank(Tank tank) {
        if (tanks[tank.id] != tank) {
            return;
        }
        tanks[tank.id] = null;
        tankIds.remove(tank.id);
        mines.removeOf(tank); // in this tick's packets, before the RosterRemove of the owner
        idFreedAt[tank.id] = tick;
        events.left.add(tank.id);
        events.leftTanks.add(tank);
    }

    public int tankCount() {
        return tankIds.size();
    }
}
