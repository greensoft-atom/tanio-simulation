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
 * the last 40 s. It makes "one tank per account" hold across nodes (D115, D131, D132). Thread-safe: the polls of the nodes and the
 * /play requests change it at the same time; every change of an account is atomic.
 */
public final class InGameDirectory {

    /** A ticket is valid 30 s; the node lists its account at most about 2 s after the Hello. */
    public static final Duration TICKET_KEEP = Duration.ofSeconds(40);

    private final Map<Long, Place> places = new ConcurrentHashMap<>();

    /** Where the account plays, or where its last ticket points. */
    public Optional<Place> find(long accountId, Instant now) {
        Place place = places.get(accountId);
        return place == null || place.isTicket() && expired(place.getTicketAt(), now) ? Optional.empty() : Optional.of(place);
    }

    /**
     * The lobby signed a ticket: from now on the account belongs to that room, also before the node lists it. A ticket for the room
     * where the account has its tank is noted on that place: if the tank leaves while the ticket is valid, the room stays the
     * account's place, so the next /play doesn't sign a second ticket for another node.
     */
    public void ticketSigned(long accountId, int node, String roomId, String mode, Instant now) {
        places.compute(accountId, (id, old) -> old != null && !old.isTicket() && old.isIn(node, roomId)
                ? old.withTicketAt(now)
                : Place.ticket(accountId, node, roomId, mode, now));
    }

    /**
     * The sessions of one node, as it answered just now. An account it lists is in that room; an account it listed before and not
     * now left. When two nodes list the same account (its old tank waits on one, it plays on the other), the connected one wins,
     * else the one known first; a fresh ticket for another node wins over both: the player is on the way there.
     *
     * @return the accounts that this node lists but that play on another node: their tank here is a second one, to be kicked
     */
    public List<Long> nodeSessions(int node, List<Session> sessions, Instant now) {
        Set<Long> listed = new HashSet<>();
        List<Long> elsewhere = new ArrayList<>();
        for (Session s : sessions) {
            listed.add(s.getAccountId());
            Place kept = places.compute(s.getAccountId(), (id, old) -> merge(old, node, s, now));
            if (kept.getNode() != node) {
                elsewhere.add(s.getAccountId());
            }
        }
        for (Map.Entry<Long, Place> e : places.entrySet()) {
            Place p = e.getValue();
            if (p.isTicket()) {
                if (expired(p.getTicketAt(), now)) {
                    places.remove(e.getKey(), p);
                }
            } else if (p.getNode() == node && !listed.contains(e.getKey())) {
                if (p.getTicketAt() != null && !expired(p.getTicketAt(), now)) {
                    places.replace(e.getKey(), p, p.asTicket());
                } else {
                    places.remove(e.getKey(), p);
                }
            }
        }
        return elsewhere;
    }

    private static Place merge(Place old, int node, Session s, Instant now) {
        boolean sameRoom = old != null && old.isIn(node, s.getRoomId());
        Place fresh = new Place(s.getAccountId(), node, s.getRoomId(), s.getMode(), false, s.isConnected(),
                sameRoom && !old.isTicket() ? old.getSince() : now, sameRoom ? old.getTicketAt() : null);
        if (old == null || old.getNode() == node) {
            return fresh;
        }
        if (old.isTicket()) {
            return expired(old.getTicketAt(), now) ? fresh : old;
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

    private static boolean expired(Instant ticketAt, Instant now) {
        return !now.isBefore(ticketAt.plus(TICKET_KEEP));
    }
}
