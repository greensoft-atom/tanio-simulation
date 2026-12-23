package io.tanio.player.liveops.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The daily set: drawn by weight, without repeats (liveops.md §2.2). */
final class QuestDraw {

    private QuestDraw() {
    }

    /** @return at most count quests of the pool, in the order of the pool */
    static List<Quest> draw(List<Quest> pool, int count, Random random) {
        if (count >= pool.size()) {
            return new ArrayList<>(pool);
        }
        List<Quest> left = new ArrayList<>(pool);
        List<Quest> drawn = new ArrayList<>();
        long total = left.stream().mapToLong(quest -> quest.getDef().getWeight()).sum();
        while (drawn.size() < count) {
            long pick = (long) (random.nextDouble() * total);
            for (int i = 0; i < left.size(); i++) {
                int weight = left.get(i).getDef().getWeight();
                if (pick < weight || i == left.size() - 1) {
                    drawn.add(left.remove(i));
                    total -= weight;
                    break;
                }
                pick -= weight;
            }
        }
        drawn.sort((a, b) -> Integer.compare(pool.indexOf(a), pool.indexOf(b)));
        return drawn;
    }
}
