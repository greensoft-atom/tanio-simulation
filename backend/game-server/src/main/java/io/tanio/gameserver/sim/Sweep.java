package io.tanio.gameserver.sim;

/**
 * Swept tests over one tick (movement-and-physics.md §10, rule 3): two things touch if they touch at any moment of the tick,
 * not only at its end, so a fast bullet never jumps over a target. Each test returns the first moment of touching as a share of
 * the tick (0–1), or −1.
 */
final class Sweep {

    static final double MISS = -1;

    private Sweep() {
    }

    /**
     * Two circles that both move in a straight line: A from (ax0, az0) to (ax1, az1), B from (bx0, bz0) to (bx1, bz1).
     */
    static double circles(double ax0, double az0, double ax1, double az1, double bx0, double bz0, double bx1, double bz1,
            double radii) {
        double dx = ax0 - bx0;
        double dz = az0 - bz0;
        double c = dx * dx + dz * dz - radii * radii;
        if (c <= 0) {
            return 0;
        }
        double mx = (ax1 - ax0) - (bx1 - bx0);
        double mz = (az1 - az0) - (bz1 - bz0);
        double a = mx * mx + mz * mz;
        if (a == 0) {
            return MISS;
        }
        double b = dx * mx + dz * mz;
        if (b >= 0) {
            return MISS;
        }
        double disc = b * b - a * c;
        if (disc < 0) {
            return MISS;
        }
        double t = (-b - Math.sqrt(disc)) / a;
        return t <= 1 ? t : MISS;
    }

    /**
     * A circle of `radius` moving from (x0, z0) to (x1, z1) against a square that stands still (a shape or a gem). The square is
     * made larger by the radius on every side; the corners are counted as square, at most 0.4 × radius too generous
     * (chosen by the assistant, D121).
     */
    static double circleBox(double x0, double z0, double x1, double z1, double radius, double boxX, double boxZ, double half) {
        double reach = half + radius;
        double enter = 0;
        double exit = 1;
        double dx = x1 - x0;
        double dz = z1 - z0;
        if (dx == 0) {
            if (Math.abs(x0 - boxX) > reach) {
                return MISS;
            }
        } else {
            double t1 = (boxX - reach - x0) / dx;
            double t2 = (boxX + reach - x0) / dx;
            enter = Math.max(enter, Math.min(t1, t2));
            exit = Math.min(exit, Math.max(t1, t2));
        }
        if (dz == 0) {
            if (Math.abs(z0 - boxZ) > reach) {
                return MISS;
            }
        } else {
            double t1 = (boxZ - reach - z0) / dz;
            double t2 = (boxZ + reach - z0) / dz;
            enter = Math.max(enter, Math.min(t1, t2));
            exit = Math.min(exit, Math.max(t1, t2));
        }
        return enter <= exit ? enter : MISS;
    }
}
