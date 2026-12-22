package io.tanio.gameserver.bot;

import io.tanio.game.data.Stat;

/**
 * How a bot spends its skill points (realtime-and-rooms.md §8): a weight per stat, so bots look different. The next point goes to
 * the stat with the fewest points for its weight; a stat with weight 0 gets points only when all others are full.
 */
enum BotPlan {

    //        health regen body  b.speed b.dmg reload move  pen.
    BULLETS(0, 0, 0, 2, 3, 3, 1, 3),
    BODY(3, 2, 3, 0, 0, 0, 3, 0),
    SPEED(1, 0, 0, 2, 1, 2, 3, 1),
    BALANCED(1, 1, 1, 1, 1, 1, 1, 1);

    private final int[] weights;

    BotPlan(int... weights) {
        if (weights.length != Stat.values().length) {
            throw new IllegalArgumentException("one weight per stat");
        }
        this.weights = weights;
    }

    /** @return the stat id for the next point, or −1 if every stat is full */
    int nextStat(int[] points, int maxPerStat) {
        int best = -1;
        double bestShare = Double.MAX_VALUE;
        for (int s = 0; s < weights.length; s++) {
            if (weights[s] > 0 && points[s] < maxPerStat && (double) points[s] / weights[s] < bestShare) {
                best = s;
                bestShare = (double) points[s] / weights[s];
            }
        }
        if (best >= 0) {
            return best;
        }
        for (int s = 0; s < points.length; s++) {
            if (points[s] < maxPerStat) {
                return s;
            }
        }
        return -1;
    }
}
