package io.tanio.gameserver.view;

import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.Arrays;

/**
 * The top 10 of a room by battle exp, bots included, made once per second (game-protocol.md §5.1). At the same score the lower
 * tank id is higher. Dead tanks have no rank.
 */
public final class Leaderboard {

    public static final int SIZE = 10;
    public static final int EVERY_TICKS = 20;

    private final int[] order = new int[256];
    private int count;
    /** Rank by tank id: 1 = first, 0 = dead or not in the room. */
    private final int[] rank = new int[256];

    public void update(World world) {
        Arrays.fill(rank, 0);
        count = 0;
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (!tank.alive || tank.dominator) {
                continue;
            }
            int at = count++;
            while (at > 0 && isBefore(tank, world.tanks[order[at - 1]])) {
                order[at] = order[at - 1];
                at--;
            }
            order[at] = tank.id;
        }
        for (int i = 0; i < count; i++) {
            rank[order[i]] = Math.min(255, i + 1);
        }
    }

    private static boolean isBefore(Tank a, Tank b) {
        long scoreA = score(a);
        long scoreB = score(b);
        return scoreA > scoreB || scoreA == scoreB && a.id < b.id;
    }

    public static long score(Tank tank) {
        return (long) Math.floor(tank.exp);
    }

    /** Rows shown: at most 10. */
    public int rows() {
        return Math.min(SIZE, count);
    }

    public int tankAt(int row) {
        return order[row];
    }

    public int rankOf(int tankId) {
        return rank[tankId];
    }
}
