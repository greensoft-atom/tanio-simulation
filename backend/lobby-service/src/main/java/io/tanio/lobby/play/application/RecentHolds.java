package io.tanio.lobby.play.application;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * The seats this lobby reserved in the last 3 s, per room. A room counts its held seats once per second, and the lobby asks once
 * per second, so a reservation shows in the status up to about 2 s later. Until then the room choice adds these (lobby.md §4.1,
 * step 3). Counting one twice for a moment only makes the room look a little fuller.
 */
@Component
class RecentHolds {

    static final Duration KEEP = Duration.ofSeconds(3);

    /** "node/room" → the times of the reservations, oldest first. */
    private final Map<String, Deque<Instant>> holds = new HashMap<>();

    synchronized void add(int node, String roomId, Instant now) {
        sweep(now);
        holds.computeIfAbsent(node + "/" + roomId, k -> new ArrayDeque<>()).addLast(now);
    }

    synchronized int count(int node, String roomId, Instant now) {
        Deque<Instant> times = holds.get(node + "/" + roomId);
        if (times == null) {
            return 0;
        }
        int count = 0;
        for (Instant at : times) {
            if (now.isBefore(at.plus(KEEP))) {
                count++;
            }
        }
        return count;
    }

    /** All rooms of the node together: a new room isn't in the status yet. */
    synchronized int countOnNode(int node, Instant now) {
        int count = 0;
        String prefix = node + "/";
        for (Map.Entry<String, Deque<Instant>> e : holds.entrySet()) {
            if (e.getKey().startsWith(prefix)) {
                for (Instant at : e.getValue()) {
                    if (now.isBefore(at.plus(KEEP))) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    /** The rooms of the node with a reservation of the last 3 s that its status doesn't list yet: rooms it just opened. */
    synchronized int newRooms(int node, Set<String> listed, Instant now) {
        int count = 0;
        String prefix = node + "/";
        for (Map.Entry<String, Deque<Instant>> e : holds.entrySet()) {
            if (e.getKey().startsWith(prefix) && !listed.contains(e.getKey().substring(prefix.length()))) {
                for (Instant at : e.getValue()) {
                    if (now.isBefore(at.plus(KEEP))) {
                        count++;
                        break;
                    }
                }
            }
        }
        return count;
    }

    private void sweep(Instant now) {
        Iterator<Deque<Instant>> rooms = holds.values().iterator();
        while (rooms.hasNext()) {
            Deque<Instant> times = rooms.next();
            while (!times.isEmpty() && !now.isBefore(times.peekFirst().plus(KEEP))) {
                times.removeFirst();
            }
            if (times.isEmpty()) {
                rooms.remove();
            }
        }
    }
}
