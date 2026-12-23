package io.tanio.gameserver.world;

/**
 * The mines of a room (economy-and-shop.md §4.1): a short list, because a tank has at most two out. The id is the protocol id,
 * counted up per room; a mine that ends is replaced by the last one, so the slots stay dense.
 */
public final class Mines {

    /** 20 humans × 2 mines, with room to spare. */
    public static final int CAPACITY = 64;

    public final int[] id = new int[CAPACITY];
    public final Tank[] owner = new Tank[CAPACITY];
    /** The owner's life when it dropped the mine: a kill pays only that life, like a bullet. */
    public final int[] ownerLife = new int[CAPACITY];
    public final double[] x = new double[CAPACITY];
    public final double[] z = new double[CAPACITY];
    /** From this tick it explodes when an enemy touches it. */
    public final long[] armTick = new long[CAPACITY];
    /** At this tick it is gone. */
    public final long[] endTick = new long[CAPACITY];
    private int size;
    private int nextId = 1;

    public int size() {
        return size;
    }

    /** @return the slot of the new mine, or −1 if the list is full */
    public int add(Tank tank, double atX, double atZ, long arm, long end) {
        if (size == CAPACITY) {
            return -1;
        }
        int slot = size++;
        id[slot] = nextId;
        nextId = nextId == 0xFFFF ? 1 : nextId + 1;
        owner[slot] = tank;
        ownerLife[slot] = tank.life;
        x[slot] = atX;
        z[slot] = atZ;
        armTick[slot] = arm;
        endTick[slot] = end;
        return slot;
    }

    /** The last mine moves into the slot. */
    public void remove(int slot) {
        int last = --size;
        id[slot] = id[last];
        owner[slot] = owner[last];
        ownerLife[slot] = ownerLife[last];
        x[slot] = x[last];
        z[slot] = z[last];
        armTick[slot] = armTick[last];
        endTick[slot] = endTick[last];
        owner[last] = null;
    }

    /** Every mine: a match starts or ends (game-modes.md §8). The packets of this tick tell the clients (MineLeave). */
    public void clear() {
        for (int slot = size - 1; slot >= 0; slot--) {
            remove(slot);
        }
    }

    /** All mines of this tank: it left the room. */
    public void removeOf(Tank tank) {
        for (int slot = size - 1; slot >= 0; slot--) {
            if (owner[slot] == tank) {
                remove(slot);
            }
        }
    }

    /** The mines of this tank that lie now. */
    public int countOf(Tank tank) {
        int count = 0;
        for (int slot = 0; slot < size; slot++) {
            if (owner[slot] == tank) {
                count++;
            }
        }
        return count;
    }

    /** The slot of a mine id, or −1. */
    public int slotOf(int mineId) {
        for (int slot = 0; slot < size; slot++) {
            if (id[slot] == mineId) {
                return slot;
            }
        }
        return -1;
    }
}
