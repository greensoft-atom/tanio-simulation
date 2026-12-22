package io.tanio.gameserver.world;

import java.util.Arrays;

/**
 * All flying bullets of a room as arrays, one per field (realtime-and-rooms.md §5.4): up to a few thousand, without an object
 * per bullet. The slots 0 … size − 1 are in the order of firing, so the bullet ids grow with the slot, and "bullets by id"
 * (the order of damage) is the slot order. {@link #removeEnded()} closes the gaps once per tick and keeps the order.
 *
 * <p>The protocol id of a bullet is counted up per room and wraps at 65,536 (game-protocol.md §3.5); the entity serial is
 * separate, so the ids of a volley are always consecutive.
 *
 * <p>A bullet flies straight from its start point; its place is a formula of its age (movement-and-physics.md §3), so a
 * client computes the same place from the {@code Volley}.
 */
public final class Bullets {

    private int size;

    /** Entity serial, for the touching pairs. */
    public int[] serial;
    /** The protocol id (u16): counted up per room, the bullets of a volley have consecutive ids. */
    public int[] id;
    public int[] ownerId;
    /** The owner's life when it fired: only that life gets kills, exp and gems from the bullet. */
    public int[] ownerLife;
    public long[] startTick;
    public double[] startX;
    public double[] startZ;
    public double[] dirX;
    public double[] dirZ;
    /** The Bullet Speed stat, rounded to the wire value (speed16). */
    public double[] speed;
    public double[] radius;
    /** 60 u × the view factor of the shooter's class (D62). */
    public double[] range;
    /** Fixed at the shot (D87). */
    public double[] damage;
    /** The penetration budget, fixed at the shot, and how much of it is used. */
    public double[] penetration;
    /** Penetration without the persistent bonus: what an enemy bullet or drone pays for hitting this one (D76). */
    public double[] penetrationFight;
    public double[] used;
    /** The place at the start and at the end of this tick (swept collisions). */
    public double[] prevX;
    public double[] prevZ;
    public double[] x;
    public double[] z;
    /** Set when the bullet hits its last thing, its range or its lifetime; removed at the end of the tick. */
    public boolean[] ended;

    public Bullets(int capacity) {
        allocate(Math.max(16, capacity));
    }

    public int size() {
        return size;
    }

    /** @return the slot of a new bullet; the caller fills every field */
    public int add() {
        if (size == serial.length) {
            allocate(size * 2);
        }
        ended[size] = false;
        used[size] = 0;
        return size++;
    }

    public boolean isUsedUp(int slot) {
        return used[slot] >= penetration[slot] - 1e-9;
    }

    /** Removes the ended bullets and moves the others down, in the same order. */
    public void removeEnded() {
        int to = 0;
        for (int from = 0; from < size; from++) {
            if (ended[from]) {
                continue;
            }
            if (to != from) {
                move(from, to);
            }
            to++;
        }
        size = to;
    }

    public void clear() {
        size = 0;
    }

    private void move(int from, int to) {
        serial[to] = serial[from];
        id[to] = id[from];
        ownerId[to] = ownerId[from];
        ownerLife[to] = ownerLife[from];
        startTick[to] = startTick[from];
        startX[to] = startX[from];
        startZ[to] = startZ[from];
        dirX[to] = dirX[from];
        dirZ[to] = dirZ[from];
        speed[to] = speed[from];
        radius[to] = radius[from];
        range[to] = range[from];
        damage[to] = damage[from];
        penetration[to] = penetration[from];
        penetrationFight[to] = penetrationFight[from];
        used[to] = used[from];
        prevX[to] = prevX[from];
        prevZ[to] = prevZ[from];
        x[to] = x[from];
        z[to] = z[from];
        ended[to] = false;
    }

    private void allocate(int capacity) {
        serial = serial == null ? new int[capacity] : Arrays.copyOf(serial, capacity);
        id = id == null ? new int[capacity] : Arrays.copyOf(id, capacity);
        ownerId = ownerId == null ? new int[capacity] : Arrays.copyOf(ownerId, capacity);
        ownerLife = ownerLife == null ? new int[capacity] : Arrays.copyOf(ownerLife, capacity);
        startTick = startTick == null ? new long[capacity] : Arrays.copyOf(startTick, capacity);
        startX = grow(startX, capacity);
        startZ = grow(startZ, capacity);
        dirX = grow(dirX, capacity);
        dirZ = grow(dirZ, capacity);
        speed = grow(speed, capacity);
        radius = grow(radius, capacity);
        range = grow(range, capacity);
        damage = grow(damage, capacity);
        penetration = grow(penetration, capacity);
        penetrationFight = grow(penetrationFight, capacity);
        used = grow(used, capacity);
        prevX = grow(prevX, capacity);
        prevZ = grow(prevZ, capacity);
        x = grow(x, capacity);
        z = grow(z, capacity);
        ended = ended == null ? new boolean[capacity] : Arrays.copyOf(ended, capacity);
    }

    private static double[] grow(double[] values, int capacity) {
        return values == null ? new double[capacity] : Arrays.copyOf(values, capacity);
    }
}
