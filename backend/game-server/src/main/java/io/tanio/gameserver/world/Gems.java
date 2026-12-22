package io.tanio.gameserver.world;

/**
 * The gems of a room in fixed slots: the slot is the protocol id. A gem that is taken comes back 10–20 s later at another place
 * (realtime-and-rooms.md §3).
 */
public final class Gems {

    public final double[] x;
    public final double[] z;
    /** Entity serial of this appearance; 0 while the gem is away. */
    public final int[] serial;
    /** The tick when an away gem comes back. */
    public final long[] backAtTick;

    public Gems(int count) {
        x = new double[count];
        z = new double[count];
        serial = new int[count];
        backAtTick = new long[count];
    }

    public int count() {
        return x.length;
    }

    public boolean isThere(int slot) {
        return serial[slot] != 0;
    }
}
