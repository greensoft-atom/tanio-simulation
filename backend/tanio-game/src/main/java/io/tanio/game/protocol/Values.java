package io.tanio.game.protocol;

/**
 * The game values of game-protocol.md §3.3: from units, radians and shares to their numbers on the wire, and back.
 * Angles turn clockwise from up (+z): the direction of angle a is (sin a, cos a).
 *
 * <p>Values that the client simulates (volley origin, aim, bullet speed) are rounded with these methods <b>before</b> the
 * server uses them (§3.4), so client and server fly every bullet on the same line.
 */
public final class Values {

    /** pos: 1/64 u per step. */
    public static final double POS_STEPS_PER_UNIT = 64;
    /** Drone offsets: 1/4 u per step. */
    public static final double DRONE_STEPS_PER_UNIT = 4;
    public static final double SPEED_STEPS_PER_UNIT = 256;
    private static final double TURN = 2 * Math.PI;

    private Values() {
    }

    /** A coordinate as i16 in 1/64 u (±511.98 u). */
    public static int pos(double units) {
        long value = Math.round(units * POS_STEPS_PER_UNIT);
        if (value < Short.MIN_VALUE || value > Short.MAX_VALUE) {
            throw new IllegalArgumentException(units + " u is outside the range of pos");
        }
        return (int) value;
    }

    public static double posToUnits(int wire) {
        return wire / POS_STEPS_PER_UNIT;
    }

    /** Whether a move fits into a small move of TankUpdate: i8 in 1/64 u, up to ±1.98 u. */
    public static boolean fitsSmallMove(int fromWire, int toWire) {
        int delta = toWire - fromWire;
        return delta >= -128 && delta <= 127;
    }

    /** A drone position relative to its tank, as i8 in 1/4 u (±31.75 u). */
    public static int droneOffset(double units) {
        long value = Math.round(units * DRONE_STEPS_PER_UNIT);
        return (int) Math.max(-128, Math.min(127, value));
    }

    public static double droneOffsetToUnits(int wire) {
        return wire / DRONE_STEPS_PER_UNIT;
    }

    /** ang16: 65,536 steps per turn. Any angle is turned into 0 … 65,535. */
    public static int ang16(double radians) {
        return (int) (Math.round(radians / TURN * 65536) & 0xFFFF);
    }

    public static double ang16ToRadians(int wire) {
        return wire / 65536.0 * TURN;
    }

    /** ang8: 256 steps per turn, only for drawing (the turret of other tanks). */
    public static int ang8(double radians) {
        return (int) (Math.round(radians / TURN * 256) & 0xFF);
    }

    public static double ang8ToRadians(int wire) {
        return wire / 256.0 * TURN;
    }

    /** frac8: a share of 0 … 1 as 0 … 255. Anything above 0 is at least 1, so a living thing never looks dead. */
    public static int frac8(double share) {
        if (!(share > 0)) {
            return 0;
        }
        return (int) Math.max(1, Math.min(255, Math.round(share * 255)));
    }

    public static double frac8ToShare(int wire) {
        return wire / 255.0;
    }

    /** speed16: 1/256 u/s per step, 0 … 255.99 u/s. */
    public static int speed16(double unitsPerSecond) {
        long value = Math.round(unitsPerSecond * SPEED_STEPS_PER_UNIT);
        if (value < 0 || value > 0xFFFF) {
            throw new IllegalArgumentException(unitsPerSecond + " u/s is outside the range of speed16");
        }
        return (int) value;
    }

    public static double speed16ToUnits(int wire) {
        return wire / SPEED_STEPS_PER_UNIT;
    }

    /** a − b for numbers that wrap at 65,536 (seq, lastTick), as in RFC 1982: positive if a is newer. */
    public static int serialDiff16(int a, int b) {
        return (short) (a - b);
    }
}
