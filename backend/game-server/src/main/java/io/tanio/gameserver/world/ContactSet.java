package io.tanio.gameserver.world;

import java.util.Arrays;

/**
 * The pairs of things that touch (movement-and-physics.md §10, rule 4): two entity serials in one long, without boxing. A room
 * keeps the set of the last tick and the set of this tick; a pair that is new does damage once (D89).
 */
public final class ContactSet {

    private static final long EMPTY = 0;

    private long[] slots;
    private int size;

    public ContactSet(int capacity) {
        slots = new long[Integer.highestOneBit(Math.max(16, capacity) * 2 - 1) * 2];
    }

    /** The same key for (a, b) and (b, a). Serials are never 0, so a key is never 0. */
    public static long key(int serialA, int serialB) {
        int low = Math.min(serialA, serialB);
        int high = Math.max(serialA, serialB);
        return (long) high << 32 | low & 0xFFFFFFFFL;
    }

    /** @return true if the key wasn't in the set */
    public boolean add(long key) {
        if ((size + 1) * 2 > slots.length) {
            grow();
        }
        int mask = slots.length - 1;
        int i = hash(key) & mask;
        while (slots[i] != EMPTY) {
            if (slots[i] == key) {
                return false;
            }
            i = (i + 1) & mask;
        }
        slots[i] = key;
        size++;
        return true;
    }

    public boolean contains(long key) {
        int mask = slots.length - 1;
        int i = hash(key) & mask;
        while (slots[i] != EMPTY) {
            if (slots[i] == key) {
                return true;
            }
            i = (i + 1) & mask;
        }
        return false;
    }

    public int size() {
        return size;
    }

    public void clear() {
        if (size > 0) {
            Arrays.fill(slots, EMPTY);
            size = 0;
        }
    }

    private void grow() {
        long[] old = slots;
        slots = new long[old.length * 2];
        size = 0;
        for (long key : old) {
            if (key != EMPTY) {
                add(key);
            }
        }
    }

    private static int hash(long key) {
        long h = key * 0x9E3779B97F4A7C15L;
        return (int) (h ^ h >>> 32);
    }
}
