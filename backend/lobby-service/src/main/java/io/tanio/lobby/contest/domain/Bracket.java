package io.tanio.lobby.contest.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Makes the bracket of a tournament (guild-battles.md §5.3, D186): the size is the next power of 2, the usual seed positions (1 v 8,
 * 4 v 5, 2 v 7, 3 v 6), and the top seeds get the byes. More than half the places are taken, so no slot of round 1 is empty.
 */
public final class Bracket {

    private Bracket() {
    }

    /** The size of the bracket for this many guilds (at least 2): the next power of 2. */
    public static int size(int guilds) {
        return Integer.highestOneBit(guilds - 1) << 1;
    }

    /** The seeds in the order of the slots: 8 → 1, 8, 4, 5, 2, 7, 3, 6 (slot 0 is 1 v 8). */
    public static List<Integer> seedOrder(int size) {
        List<Integer> order = Collections.singletonList(1);
        while (order.size() < size) {
            int next = order.size() * 2;
            List<Integer> more = new ArrayList<>();
            for (int seed : order) {
                more.add(seed);
                more.add(next + 1 - seed);
            }
            order = more;
        }
        return order;
    }

    /**
     * Every slot of every round, each due at its round's time. In round 1 a seed without an opponent (a bye) is decided at once and
     * takes its side in round 2.
     *
     * @param seeded the guilds, the best seed first (at least 2)
     */
    public static List<ContestBracket> make(long contestId, List<Long> seeded, Instant startsAt, Instant now) {
        int size = size(seeded.size());
        int rounds = TournamentRules.rounds(size);
        List<List<ContestBracket>> byRound = new ArrayList<>();
        for (int round = 1; round <= rounds; round++) {
            List<ContestBracket> slots = new ArrayList<>();
            for (int slot = 0; slot < size >> round; slot++) {
                slots.add(ContestBracket.of(contestId, round, slot, null, null, TournamentRules.roundAt(startsAt, round)));
            }
            byRound.add(slots);
        }
        List<Integer> order = seedOrder(size);
        for (int slot = 0; slot < size / 2; slot++) {
            ContestBracket first = byRound.get(0).get(slot);
            Long a = guildOf(seeded, order.get(2 * slot));
            Long b = guildOf(seeded, order.get(2 * slot + 1));
            first.filled(true, a); // the better seed: never a bye
            if (b == null) {
                first.bye(a, now);
                if (rounds > 1) {
                    byRound.get(1).get(slot / 2).filled(slot % 2 == 0, a);
                }
            } else {
                first.filled(false, b);
            }
        }
        List<ContestBracket> all = new ArrayList<>();
        byRound.forEach(all::addAll);
        return all;
    }

    private static Long guildOf(List<Long> seeded, int seed) {
        return seed <= seeded.size() ? seeded.get(seed - 1) : null;
    }
}
