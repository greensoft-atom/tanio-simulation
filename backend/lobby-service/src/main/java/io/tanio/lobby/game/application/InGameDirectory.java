package io.tanio.lobby.game.application;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who has a tank where (lobby.md §5): from the sessions of the nodes, once per second, and from the tickets this lobby signed in
 * the last 40 s. It makes "one tank per account" hold across nodes (D115, D131). Thread-safe: the polls of the nodes and the
 * /play requests change it at the same time; every change of an account is atomic.
 */
public final class InGameDirectory {

    /** A ticket is valid 30 s; the node lists its account at most about 2 s after the Hello. */
    public static final Duration TICKET_KEEP = Duration.ofSeconds(40);

    private final Map<Long, Place> places = new ConcurrentHashMap<>();

    /** Where the account plays, or where its last ticket points. */
    public Optional<Place> find(long accountId, Instant now) {
        Place place = places.get(accountId);
        return place == null || place.isTicket() && expired(place, now) ? Optional.empty() : Optional.of(place);
    }

    /** The lobby signed a ticket: from now on the account belongs to that room, also before the node lists it. */
    public void ticketSigned(long accountId, int node, String roomId, String mode, Instant now) {
        places.compute(accountId, (id, old) -> old != null && !old.isTicket() && old.isIn(node, roomId)
                ? old
                : new Place(accountId, node, roomId, mode, true, false, now));
    }

    /**
     * The sessions of one node, as it answered just now. An account it lists is in that room; an account it listed before and not
     * now left. When two nodes list the same account (its old tank waits on one, it plays on the other), the connected one wins,
     * and a fresh ticket for another node wins over both: the player is on the way there.
     */
    public void nodeSessions(int node, List<Session> sessions, Instant now) {
        Set<Long> listed = new HashSet<>();
        for (Session s : sessions) {
            listed.add(s.getAccountId());
            places.compute(s.getAccountId(), (id, old) -> merge(old, node, s, now));
        }
        for (Map.Entry<Long, Place> e : places.entrySet()) {
            Place p = e.getValue();
            boolean left = !p.isTicket() && p.getNode() == node && !listed.contains(e.getKey());
            if (left || p.isTicket() && expired(p, now)) {
                places.remove(e.getKey(), p);
            }
        }
    }

    private static Place merge(Place old, int node, Session s, Instant now) {
        Place fresh = new Place(s.getAccountId(), node, s.getRoomId(), s.getMode(), false, s.isConnected(),
                old != null && !old.isTicket() && old.isIn(node, s.getRoomId()) ? old.getSince() : now);
        if (old == null || old.getNode() == node) {
            return fresh;
        }
        if (old.isTicket()) {
            return expired(old, now) ? fresh : old;
        }
        return s.isConnected() && !old.isConnected() ? fresh : old;
    }

    /** The node doesn't answer: nobody plays there any more, and its tickets can't be used. */
    public void nodeDown(int node) {
        for (Map.Entry<Long, Place> e : places.entrySet()) {
            if (e.getValue().getNode() == node) {
                places.remove(e.getKey(), e.getValue());
            }
        }
    }

    /** The accounts that the nodes list, without the tickets. */
    public List<Place> inGame() {
        List<Place> result = new ArrayList<>();
        for (Place p : places.values()) {
            if (!p.isTicket()) {
                result.add(p);
            }
        }
        return result;
    }

    private static boolean expired(Place ticket, Instant now) {
        return !now.isBefore(ticket.getSince().plus(TICKET_KEEP));
    }
}
