package io.tanio.loadtest;

import java.util.concurrent.atomic.AtomicLongArray;

/** Counts values in steps of 1 (for example ms), from 0 to max − 1; larger values count in the last step. */
final class Histogram {

    private final AtomicLongArray counts;

    Histogram(int max) {
        counts = new AtomicLongArray(max);
    }

    void add(long value) {
        counts.incrementAndGet((int) Math.max(0, Math.min(value, counts.length() - 1)));
    }

    /** All counts until now, to compare with a later one. */
    long[] snapshot() {
        long[] copy = new long[counts.length()];
        for (int i = 0; i < copy.length; i++) {
            copy[i] = counts.get(i);
        }
        return copy;
    }

    /** The counts added since an earlier snapshot. */
    static long[] since(long[] now, long[] before) {
        long[] diff = new long[now.length];
        for (int i = 0; i < now.length; i++) {
            diff[i] = now[i] - before[i];
        }
        return diff;
    }

    /** @param share 0.99 for p99 @return the smallest value that this share of the counts doesn't exceed; −1 without counts */
    static int percentile(long[] counts, double share) {
        long total = 0;
        for (long c : counts) {
            total += c;
        }
        if (total == 0) {
            return -1;
        }
        long needed = (long) Math.ceil(total * share);
        long seen = 0;
        for (int i = 0; i < counts.length; i++) {
            seen += counts[i];
            if (seen >= needed) {
                return i;
            }
        }
        return counts.length - 1;
    }

    /** The largest value with a count; −1 without counts. */
    static int max(long[] counts) {
        for (int i = counts.length - 1; i >= 0; i--) {
            if (counts[i] > 0) {
                return i;
            }
        }
        return -1;
    }
}
