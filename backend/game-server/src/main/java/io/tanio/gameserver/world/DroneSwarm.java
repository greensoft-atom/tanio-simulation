package io.tanio.gameserver.world;

import java.util.Arrays;

/**
 * The drones of one tank of a drone class (tank-classes.md §6, D89, D90). The place on the ring is the drone's id: bit i of the
 * protocol's {@code alive} mask. A place is new (its drone hasn't come yet), alive, or away (destroyed, back after one reload).
 * Positions are relative to the tank, so the group moves with it.
 */
public final class DroneSwarm {

    /** The size of the protocol's mask. */
    public static final int MAX_PLACES = 16;

    /** Places of the current class; 0 for a class without drones. */
    public int places;
    /** The hit radius at scale 1 (a square drone is a circle of the same area). */
    public double radiusAtScale1;
    /** Bit i = place i has a living drone. */
    public int aliveMask;
    /** Bit i = the drone of place i was destroyed and comes back when its clock ends. */
    public int awayMask;

    public final double[] comeBackIn = new double[MAX_PLACES];
    public final int[] serial = new int[MAX_PLACES];
    /** Fixed when the drone appears; used is what its hits took (D89). */
    public final double[] penetration = new double[MAX_PLACES];
    public final double[] penetrationFight = new double[MAX_PLACES];
    public final double[] used = new double[MAX_PLACES];
    /** Place relative to the tank. */
    public final double[] relX = new double[MAX_PLACES];
    public final double[] relZ = new double[MAX_PLACES];
    /** Place in the world at the start and at the end of this tick (swept collisions). */
    public final double[] prevX = new double[MAX_PLACES];
    public final double[] prevZ = new double[MAX_PLACES];
    public final double[] x = new double[MAX_PLACES];
    public final double[] z = new double[MAX_PLACES];

    public boolean isAlive(int place) {
        return (aliveMask & 1 << place) != 0;
    }

    public boolean isUsedUp(int place) {
        return used[place] >= penetration[place] - 1e-9;
    }

    /** No drones at all: after a death and at a class choice. The new ones come one by one (tank-classes.md §8, rule 12). */
    public void reset(int places, double radiusAtScale1) {
        if (places > MAX_PLACES) {
            throw new IllegalArgumentException(places + " drones, the protocol has room for " + MAX_PLACES);
        }
        this.places = places;
        this.radiusAtScale1 = radiusAtScale1;
        aliveMask = 0;
        awayMask = 0;
        Arrays.fill(serial, 0);
    }

    /** The lowest place whose drone hasn't come yet, or −1. */
    public int nextNewPlace() {
        int taken = aliveMask | awayMask;
        for (int i = 0; i < places; i++) {
            if ((taken & 1 << i) == 0) {
                return i;
            }
        }
        return -1;
    }
}
