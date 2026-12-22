package io.tanio.gameserver.sim;

import io.tanio.game.data.BattleRules;
import io.tanio.game.data.Stat;
import io.tanio.gameserver.world.Tank;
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

    public Motion(BattleRules battle, double tankBorder) {
        this.topSpeedPerMove = battle.getMovement().getTopSpeedPerMove();
        this.kept = battle.getMovement().keptAfter(World.TICK);
        this.border = tankBorder;
        this.droneApproach = battle.getDrones().getApproach();
    }

    /**
     * Rule 1, in this order:
     * <pre>
     *   target   = direction × strength × 0.44 × Move stat
     *   velocity = target + (velocity − target) × 0.899
     *   limit    : |velocity| ≤ speedLimit
     *   position = position + velocity × 0.05, then clamp to the border; the velocity toward the border becomes 0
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
