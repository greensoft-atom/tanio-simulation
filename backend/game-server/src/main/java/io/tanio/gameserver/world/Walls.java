package io.tanio.gameserver.world;

import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.RoomMessages;
import java.util.SplittableRandom;

/**
 * The walls of a Maze room (game-modes.md §11, D177): the square cells of the mode's grid, static for the life of the room. Every
 * other mode has none ({@link #NONE}), and then every question costs one comparison. Rows count from the top of the map (+z)
 * down, columns from the left (−x), as in the mode file and the Walls message. Outside the grid there are no walls.
 */
public final class Walls {

    public static final Walls NONE = new Walls(0, 0, 0, new boolean[0]);

    private final double half;
    private final double cell;
    /** Cells per side. */
    private final int size;
    /** By row × size + col. */
    private final boolean[] wall;
    private final int open;

    private Walls(double half, double cell, int size, boolean[] wall) {
        this.half = half;
        this.cell = cell;
        this.size = size;
        this.wall = wall;
        int count = 0;
        for (boolean w : wall) {
            count += w ? 0 : 1;
        }
        this.open = count;
    }

    public static Walls of(ModeRules rules) {
        ModeRules.Maze maze = rules.getMaze();
        if (maze == null) {
            return NONE;
        }
        int n = maze.size();
        boolean[] wall = new boolean[n * n];
        for (int row = 0; row < n; row++) {
            for (int col = 0; col < n; col++) {
                wall[row * n + col] = maze.isWall(col, row);
            }
        }
        return new Walls(rules.getMapHalfSize(), maze.getCellSize(), n, wall);
    }

    public boolean none() {
        return size == 0;
    }

    public double cellSize() {
        return cell;
    }

    /** False outside the grid. */
    public boolean isWall(int col, int row) {
        return col >= 0 && row >= 0 && col < size && row < size && wall[row * size + col];
    }

    public int colOf(double x) {
        return (int) Math.floor((x + half) / cell);
    }

    public int rowOf(double z) {
        return (int) Math.floor((half - z) / cell);
    }

    /** The first column that reaches x: as colOf, but at the side between two columns the left one, whose right side is there. */
    private int firstColAt(double x) {
        return (int) Math.ceil((x + half) / cell) - 1;
    }

    /** The first row (from the top) that reaches z: as rowOf, but at the side between two rows the upper one. */
    private int firstRowAt(double z) {
        return (int) Math.ceil((half - z) / cell) - 1;
    }

    /** The left side (smallest x) of a column. */
    public double minX(int col) {
        return -half + col * cell;
    }

    /** The top side (largest z) of a row. */
    public double maxZ(int row) {
        return half - row * cell;
    }

    /** Whether a circle overlaps a wall (only touching it isn't enough). */
    public boolean touchesCircle(double x, double z, double radius) {
        if (none()) {
            return false;
        }
        for (int row = firstRowAt(z + radius); row <= rowOf(z - radius); row++) {
            for (int col = firstColAt(x - radius); col <= colOf(x + radius); col++) {
                if (isWall(col, row)) {
                    double dx = x - clamp(x, minX(col), minX(col) + cell);
                    double dz = z - clamp(z, maxZ(row) - cell, maxZ(row));
                    if (dx * dx + dz * dz < radius * radius) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Whether a square of this half side (a shape, a gem) overlaps or touches a wall. */
    public boolean touchesSquare(double x, double z, double halfSide) {
        if (none()) {
            return false;
        }
        for (int row = firstRowAt(z + halfSide); row <= rowOf(z - halfSide); row++) {
            for (int col = firstColAt(x - halfSide); col <= colOf(x + halfSide); col++) {
                if (isWall(col, row)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether the way from (x0, z0) to (x1, z1) touches a wall: it goes through one, or starts or ends in one. */
    public boolean crosses(double x0, double z0, double x1, double z1) {
        if (none()) {
            return false;
        }
        for (int row = firstRowAt(Math.max(z0, z1)); row <= rowOf(Math.min(z0, z1)); row++) {
            for (int col = firstColAt(Math.min(x0, x1)); col <= colOf(Math.max(x0, x1)); col++) {
                if (isWall(col, row)
                        && segmentTouchesBox(minX(col), maxZ(row) - cell, minX(col) + cell, maxZ(row), x0, z0, x1, z1)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The centre of a random open cell: a place free of walls for anything up to half a cell, when no other was found. */
    public double[] openCellCentre(SplittableRandom random) {
        int pick = random.nextInt(open);
        for (int i = 0; i < wall.length; i++) {
            if (!wall[i] && pick-- == 0) {
                return new double[] {minX(i % size) + cell / 2, maxZ(i / size) - cell / 2};
            }
        }
        throw new IllegalStateException("no open cell");
    }

    /** The Walls message of the Welcome packet (game-protocol.md §5.1). */
    public RoomMessages.Walls message() {
        boolean[][] grid = new boolean[size][size];
        for (int row = 0; row < size; row++) {
            for (int col = 0; col < size; col++) {
                grid[row][col] = wall[row * size + col];
            }
        }
        return RoomMessages.Walls.of((int) cell, grid);
    }

    /**
     * Whether a segment touches the closed rectangle, an end inside it too (the slab test): the part of the segment, as t from 0
     * to 1, that lies between the sides in x, and the part between the sides in z, overlap.
     */
    public static boolean segmentTouchesBox(double minX, double minZ, double maxX, double maxZ, double x0, double z0, double x1,
            double z1) {
        double t0 = 0;
        double t1 = 1;
        double dx = x1 - x0;
        if (dx == 0) {
            if (x0 < minX || x0 > maxX) {
                return false;
            }
        } else {
            double a = (minX - x0) / dx;
            double b = (maxX - x0) / dx;
            t0 = Math.max(t0, Math.min(a, b));
            t1 = Math.min(t1, Math.max(a, b));
        }
        double dz = z1 - z0;
        if (dz == 0) {
            if (z0 < minZ || z0 > maxZ) {
                return false;
            }
        } else {
            double a = (minZ - z0) / dz;
            double b = (maxZ - z0) / dz;
            t0 = Math.max(t0, Math.min(a, b));
            t1 = Math.min(t1, Math.max(a, b));
        }
        return t0 <= t1;
    }

    private static double clamp(double value, double min, double max) {
        return value < min ? min : value > max ? max : value;
    }
}
