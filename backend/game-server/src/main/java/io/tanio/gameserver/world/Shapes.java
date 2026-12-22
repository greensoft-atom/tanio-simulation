package io.tanio.gameserver.world;

import io.tanio.game.data.ShapeType;

/**
 * The shapes of a room in fixed slots (realtime-and-rooms.md §5.4): the slot is the protocol id. Shapes stand still (D63); a
 * destroyed shape comes back at once at another place, with the same id and a new serial.
 */
public final class Shapes {

    public final ShapeType[] type;
    public final double[] x;
    public final double[] z;
    public final double[] health;
    /** Entity serial of this appearance; 0 while the slot is empty. */
    public final int[] serial;

    public Shapes(int count) {
        type = new ShapeType[count];
        x = new double[count];
        z = new double[count];
        health = new double[count];
        serial = new int[count];
    }

    public int count() {
        return type.length;
    }

    public boolean isThere(int slot) {
        return serial[slot] != 0;
    }

    /** Half the side of the square hit box. */
    public double halfSize(int slot) {
        return type[slot].getSize() / 2;
    }

    public double healthShare(int slot) {
        return health[slot] / type[slot].getHealth();
    }
}
