package io.tanio.gameserver.world;

import java.util.Arrays;

/**
 * Square cells of 16 u over the map (realtime-and-rooms.md §5.4). Each thing is entered once, into the cell of its centre; a
 * question names a box and gets everything whose centre is in a cell under the box. So the one who asks adds the size and the
 * way of the other things to its box ({@link #REACH}). Things outside the map (bullets fly on) go into the cells at the edge.
 *
 * <p>An entry is an int: the kind in the high byte, the index in the low 24 bits ({@link #ref(int, int)}).
 */
public final class SpatialGrid {

    public static final double CELL = 16;
    /**
     * How far the centre of another thing can be from the place where it touches: its radius (at most 2.1 u, an IcoSphere's
     * corner) plus its way in one tick (at most about 6 u: a fast drone that turns from one side of its tank to the other).
     * A question adds this to its box.
     */
    public static final double REACH = 10;

    public static final int TANK = 1;
    public static final int BULLET = 2;
    public static final int DRONE = 3;
    public static final int SHAPE = 4;
    public static final int GEM = 5;

    private final double min;
    private final int cellsPerSide;
    /** First entry of each cell, −1 = none. */
    private final int[] head;
    private int[] next;
    private int[] refs;
    private int size;

    /** @param halfSize the map goes from −halfSize to +halfSize */
    public SpatialGrid(double halfSize, int capacity) {
        cellsPerSide = (int) Math.ceil(2 * halfSize / CELL);
        min = -cellsPerSide * CELL / 2;
        head = new int[cellsPerSide * cellsPerSide];
        Arrays.fill(head, -1);
        next = new int[Math.max(16, capacity)];
        refs = new int[next.length];
    }

    public static int ref(int kind, int index) {
        return kind << 24 | index;
    }

    public static int kind(int ref) {
        return ref >>> 24;
    }

    public static int index(int ref) {
        return ref & 0xFFFFFF;
    }

    public void clear() {
        if (size > 0) {
            Arrays.fill(head, -1);
            size = 0;
        }
    }

    public void add(int ref, double x, double z) {
        if (size == refs.length) {
            next = Arrays.copyOf(next, size * 2);
            refs = Arrays.copyOf(refs, size * 2);
        }
        int cell = cellZ(z) * cellsPerSide + cellX(x);
        refs[size] = ref;
        next[size] = head[cell];
        head[cell] = size;
        size++;
    }

    /** Adds every entry whose centre is in a cell under the box to `out`, in a fixed order. */
    public void query(double minX, double minZ, double maxX, double maxZ, IntList out) {
        int x0 = cellX(minX);
        int x1 = cellX(maxX);
        int z0 = cellZ(minZ);
        int z1 = cellZ(maxZ);
        for (int cz = z0; cz <= z1; cz++) {
            for (int cx = x0; cx <= x1; cx++) {
                for (int e = head[cz * cellsPerSide + cx]; e >= 0; e = next[e]) {
                    out.add(refs[e]);
                }
            }
        }
    }

    public int size() {
        return size;
    }

    private int cellX(double x) {
        return clampCell((int) Math.floor((x - min) / CELL));
    }

    private int cellZ(double z) {
        return clampCell((int) Math.floor((z - min) / CELL));
    }

    private int clampCell(int cell) {
        return cell < 0 ? 0 : cell >= cellsPerSide ? cellsPerSide - 1 : cell;
    }
}
