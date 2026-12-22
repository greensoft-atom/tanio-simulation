package io.tanio.gameserver.world;

/**
 * What a player can see, like the camera of a 19.5:9 phone that doesn't turn (movement-and-physics.md §8, §10 rule 6): left and
 * right ±66 u, ahead (+z) 34 u, behind 25 u, all × the view factor of the class. A thing enters inside the box and leaves 6 u
 * farther out, so it doesn't flicker at the edge (game-protocol.md §9).
 */
public final class ViewBox {

    public static final double SIDE = 66;
    public static final double AHEAD = 34;
    public static final double BEHIND = 25;
    public static final double LEAVE_MARGIN = 6;

    private ViewBox() {
    }

    /**
     * @param cx     with cz: the centre (the own tank, or the place of its death)
     * @param factor the view factor of the viewer's class
     * @param margin added on every side: 0 to enter, {@link #LEAVE_MARGIN} to stay, the bullet range for volleys
     */
    public static boolean contains(double x, double z, double cx, double cz, double factor, double margin) {
        double dx = x - cx;
        double dz = z - cz;
        return dx >= -SIDE * factor - margin && dx <= SIDE * factor + margin && dz >= -BEHIND * factor - margin
                && dz <= AHEAD * factor + margin;
    }
}
