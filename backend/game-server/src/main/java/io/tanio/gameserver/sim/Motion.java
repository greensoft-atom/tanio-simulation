package io.tanio.gameserver.sim;

import io.tanio.game.data.BattleRules;
import io.tanio.game.data.Stat;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.Walls;
import io.tanio.gameserver.world.World;

/**
 * The movement formulas that the client runs too, for its own tank (movement-and-physics.md §10, rules 1 and 12). Kept small and
 * free of other rules, so that the C# code can be a line-by-line copy. One call is one tick of 0.05 s.
 */
public final class Motion {

    /** The largest value of a move axis: (moveX, moveZ) / 127 is direction × strength. */
    public static final double MOVE_SCALE = 127;

    private final double topSpeedPerMove;
    /** The share of the difference to the target velocity that is left after one tick: 0.88 ^ (0.05 / 0.06) = 0.899. */
    private final double kept;
    private final double border;
    private final double droneApproach;
    private final Walls walls;

    public Motion(BattleRules battle, double tankBorder, Walls walls) {
        this.topSpeedPerMove = battle.getMovement().getTopSpeedPerMove();
        this.kept = battle.getMovement().keptAfter(World.TICK);
        this.border = tankBorder;
        this.droneApproach = battle.getDrones().getApproach();
        this.walls = walls;
    }

    /**
     * Rule 1, in this order:
     * <pre>
     *   target   = direction × strength × 0.44 × Move stat
     *   velocity = target + (velocity − target) × 0.899
     *   limit    : |velocity| ≤ speedLimit
     *   position = position + velocity × 0.05, then out of the walls (Maze, rule 19), then clamp to the border; the velocity
     *              toward the border becomes 0
     * </pre>
     * Recoil and pushes were added to the velocity before (they fade by the same curve).
     */
    public void moveTank(Tank tank) {
        double mx = tank.moveX / MOVE_SCALE;
        double mz = tank.moveZ / MOVE_SCALE;
        double length = Math.sqrt(mx * mx + mz * mz);
        if (length > 1) {
            mx /= length;
            mz /= length;
        }
        double top = topSpeedPerMove * tank.stat(Stat.MOVEMENT_SPEED);
        double targetX = mx * top;
        double targetZ = mz * top;
        tank.vx = targetX + (tank.vx - targetX) * kept;
        tank.vz = targetZ + (tank.vz - targetZ) * kept;
        double speed = Math.sqrt(tank.vx * tank.vx + tank.vz * tank.vz);
        if (speed > tank.speedLimit) {
            tank.vx *= tank.speedLimit / speed;
            tank.vz *= tank.speedLimit / speed;
        }
        tank.x += tank.vx * World.TICK;
        tank.z += tank.vz * World.TICK;
        if (!walls.none()) {
            pushOutOfWalls(tank);
        }
        if (tank.x > border) {
            tank.x = border;
            tank.vx = Math.min(tank.vx, 0);
        } else if (tank.x < -border) {
            tank.x = -border;
            tank.vx = Math.max(tank.vx, 0);
        }
        if (tank.z > border) {
            tank.z = border;
            tank.vz = Math.min(tank.vz, 0);
        } else if (tank.z < -border) {
            tank.z = -border;
            tank.vz = Math.max(tank.vz, 0);
        }
    }

    /**
     * Rule 19, Maze (D177): the tank's circle is pushed out of the wall cells it overlaps, in two passes. Each pass takes the cells
     * under the box around the circle at its start, rows from the top, each row from the left. A wall cell is skipped when the
     * centre is beyond one of its sides and the cell on that side is a wall too: that cell has the nearer contact, so a straight
     * wall of several cells has no corners at its joins. Else: p = the nearest point of the cell to the centre; if it is nearer
     * than the radius, the tank moves away from it to the radius. A centre in the cell (or on its side) leaves through the
     * nearest side that has an open cell behind it (left, right, bottom, top at a tie); with walls on all four sides it goes back
     * to where its move started. The velocity into the wall becomes 0.
     */
    void pushOutOfWalls(Tank tank) {
        double r = tank.radius;
        for (int pass = 0; pass < 2; pass++) {
            int topRow = walls.rowOf(tank.z + r);
            int bottomRow = walls.rowOf(tank.z - r);
            int leftCol = walls.colOf(tank.x - r);
            int rightCol = walls.colOf(tank.x + r);
            for (int row = topRow; row <= bottomRow; row++) {
                for (int col = leftCol; col <= rightCol; col++) {
                    if (walls.isWall(col, row)) {
                        pushOut(tank, r, col, row);
                    }
                }
            }
        }
    }

    private void pushOut(Tank tank, double r, int col, int row) {
        double minX = walls.minX(col);
        double maxX = minX + walls.cellSize();
        double maxZ = walls.maxZ(row);
        double minZ = maxZ - walls.cellSize();
        boolean wallLeft = walls.isWall(col - 1, row);
        boolean wallRight = walls.isWall(col + 1, row);
        boolean wallBelow = walls.isWall(col, row + 1);
        boolean wallAbove = walls.isWall(col, row - 1);
        if (tank.x < minX && wallLeft || tank.x > maxX && wallRight || tank.z < minZ && wallBelow || tank.z > maxZ && wallAbove) {
            return;
        }
        double dx = tank.x - Math.max(minX, Math.min(maxX, tank.x));
        double dz = tank.z - Math.max(minZ, Math.min(maxZ, tank.z));
        double d2 = dx * dx + dz * dz;
        if (d2 >= r * r) {
            return;
        }
        double nx = 0;
        double nz = 0;
        double depth;
        if (d2 > 0) {
            double d = Math.sqrt(d2);
            nx = dx / d;
            nz = dz / d;
            depth = r - d;
        } else {
            double least = Double.MAX_VALUE;
            if (!wallLeft && tank.x - minX < least) {
                least = tank.x - minX;
                nx = -1;
            }
            if (!wallRight && maxX - tank.x < least) {
                least = maxX - tank.x;
                nx = 1;
            }
            if (!wallBelow && tank.z - minZ < least) {
                least = tank.z - minZ;
                nx = 0;
                nz = -1;
            }
            if (!wallAbove && maxZ - tank.z < least) {
                least = maxZ - tank.z;
                nx = 0;
                nz = 1;
            }
            if (least == Double.MAX_VALUE) {
                tank.x = tank.prevX;
                tank.z = tank.prevZ;
                tank.vx = 0;
                tank.vz = 0;
                return;
            }
            depth = least + r;
        }
        tank.x += nx * depth;
        tank.z += nz * depth;
        double into = tank.vx * nx + tank.vz * nz;
        if (into < 0) {
            tank.vx -= nx * into;
            tank.vz -= nz * into;
        }
    }

    /**
     * Rule 12: the share of a drone's way to its target that is left after one tick, e^(−0.1 × Bullet Speed × 0.05).
     * position = target + (position − target) × this.
     */
    public double droneKept(double bulletSpeed) {
        return Math.exp(-droneApproach * bulletSpeed * World.TICK);
    }

    /** The direction of an ang16 angle: clockwise from up (+z), so (sin a, cos a) (game-protocol.md §3.3). */
    public static double dirX(double radians) {
        return Math.sin(radians);
    }

    public static double dirZ(double radians) {
        return Math.cos(radians);
    }
}
