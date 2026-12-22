package io.tanio.lobby.live.application;

import io.tanio.lobby.game.application.Place;
import io.tanio.lobby.social.application.CardService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Component;

/**
 * Presence in memory (lobby.md §7, D138): for every account with a socket, a tank in a game or a socket closed less than 10 s ago,
 * what its friends see, and who these friends are. The lobby runs as one instance, so this is the whole truth.
 *
 * <p>Watchers: the friends of an account that have a socket. Friendship is mutual, so they are found from the friend lists of the
 * accounts with a socket, which are read once at the connect and then kept up to date by the friend news. An account in a game without
 * a socket needs no list of its own. The members of the same party see a change too. One lock for everything; the pushes are sent
 * after it is released. The lock of the {@link PartyBook} may be taken inside this one, never the other way round.
 *
 * <p>Each socket is known by its connection id, so the late close of a replaced socket (4409) or of one that closed during its connect
 * changes nothing. Friend news that comes while a connect reads the friends from the database is kept for that connect.
 */
@Component
@RequiredArgsConstructor
public class PresenceBook {

    private final LiveSettings settings;
    private final Sockets sockets;
    private final CardService cards;
    /** Party members see each other's presence too (lobby.md §7); a party never holds two players with a block between them. */
    private final PartyBook parties;

    private final Map<Long, Entry> entries = new HashMap<>();
    /** Only accounts with a socket: their friends. */
    private final Map<Long, Set<Long>> friendsOf = new HashMap<>();
    /** Account → the accounts with a socket that are its friends. */
    private final Map<Long, Set<Long>> watchersOf = new HashMap<>();
    /** From the last tick: the accounts that a node lists with a tank. */
    private Map<Long, Place> inGame = Collections.emptyMap();
    /** Connection id → the friend news of a connect that is reading the friends. */
    private final Map<String, Opening> openings = new HashMap<>();

    /** A connect, before it reads the friends: friend news from now on is kept for {@link #socketOpened}. */
    synchronized void opening(long accountId, String connectionId) {
        openings.put(connectionId, new Opening(accountId));
    }

    /** The connect with the friends it read; only if the socket is still the account's current one. */
    void socketOpened(long accountId, String connectionId, Collection<Long> friends, Instant now) {
        List<Push> pushes = new ArrayList<>();
        synchronized (this) {
            Opening opening = openings.remove(connectionId);
            LiveSocket current = sockets.byAccount(accountId);
            if (current == null || !current.id().equals(connectionId)) {
                return; // closed or replaced meanwhile: its close is ignored here, or comes next and finds nothing
            }
            Set<Long> own = new HashSet<>(friends);
            if (opening != null) {
                opening.applyTo(own);
            }
            unlink(accountId);
            friendsOf.put(accountId, own);
            for (Long friend : own) {
                watchersOf.computeIfAbsent(friend, k -> new HashSet<>()).add(accountId);
            }
            Entry entry = entries.computeIfAbsent(accountId, k -> new Entry());
            entry.connectionId = connectionId;
            entry.away = false;
            entry.offlineAt = null;
            evaluate(accountId, now, pushes, null);
        }
        send(pushes);
    }

    /**
     * The account's socket closed: it stays ONLINE or AWAY for 10 s, so a phone that changes networks doesn't flicker. The close of
     * another socket than the one registered (replaced, or closed before its connect got here) changes nothing.
     */
    synchronized void socketClosed(long accountId, String connectionId, Instant now) {
        openings.remove(connectionId);
        Entry entry = entries.get(accountId);
        if (entry == null || !connectionId.equals(entry.connectionId)) {
            return;
        }
        unlink(accountId);
        entry.connectionId = null;
        entry.offlineAt = now.plus(settings.getOfflineAfter());
    }

    void setAway(long accountId, boolean away, Instant now) {
        List<Push> pushes = new ArrayList<>();
        synchronized (this) {
            Entry entry = entries.get(accountId);
            if (entry == null || entry.connectionId == null) {
                return;
            }
            entry.away = away;
            evaluate(accountId, now, pushes, null);
        }
        send(pushes);
    }

    /** Both see each other from now on (if they have a socket). */
    synchronized void friendsMade(long a, long b) {
        link(a, b);
        link(b, a);
        remember(a, b, true);
    }

    synchronized void friendsParted(long a, long b) {
        unlink(a, b);
        unlink(b, a);
        remember(a, b, false);
    }

    /** From the friend list of an account with a socket, kept up to date by the friend news: a friendship ends with every block. */
    synchronized boolean isFriend(long accountId, long other) {
        Set<Long> own = friendsOf.get(accountId);
        return own != null && own.contains(other);
    }

    /** What the account's friends see now. */
    public synchronized PresenceInfo of(long accountId, Instant now) {
        return status(accountId, entries.get(accountId), inGame.get(accountId), now);
    }

    /**
     * Every second (lobby.md §7): the newest list of the nodes, the end of the 10 s after a closed socket, and the changes that had to
     * wait for the limit of one push per second. The accounts that went OFFLINE get their last_seen_at.
     */
    void tick(Collection<Place> places, Instant now) {
        Map<Long, Place> byAccount = new HashMap<>();
        for (Place place : places) {
            byAccount.put(place.getAccountId(), place);
        }
        List<Push> pushes = new ArrayList<>();
        List<Long> wentOffline = new ArrayList<>();
        synchronized (this) {
            inGame = byAccount;
            Set<Long> accounts = new HashSet<>(entries.keySet());
            accounts.addAll(byAccount.keySet());
            for (Long accountId : accounts) {
                evaluate(accountId, now, pushes, wentOffline);
            }
        }
        send(pushes);
        if (!wentOffline.isEmpty()) {
            cards.wentOffline(wentOffline, now);
        }
    }

    /** For tests and the admin page: how many accounts are tracked. */
    public synchronized int size() {
        return entries.size();
    }

    /** For tests: the friend lists, watcher lists and connects in progress; all 0 when nobody is online. */
    synchronized int[] linkSizes() {
        return new int[] {friendsOf.size(), watchersOf.size(), openings.size()};
    }

    private void evaluate(long accountId, Instant now, List<Push> pushes, List<Long> wentOffline) {
        Entry entry = entries.get(accountId);
        PresenceInfo status = status(accountId, entry, inGame.get(accountId), now);
        if (entry == null) {
            if (status.getStatus().equals(PresenceInfo.OFFLINE)) {
                return;
            }
            entry = new Entry();
            entries.put(accountId, entry);
        }
        if (!status.equals(entry.shown)) {
            if (entry.shownAt != null && now.isBefore(entry.shownAt.plus(settings.getPushEvery()))) {
                return; // the next tick pushes the newest status
            }
            Set<Long> receivers = new LinkedHashSet<>(parties.matesOf(accountId));
            Set<Long> watchers = watchersOf.get(accountId);
            if (watchers != null) {
                receivers.addAll(watchers);
            }
            if (!receivers.isEmpty()) {
                pushes.add(new Push(new ArrayList<>(receivers), status));
            }
            boolean wasOnline = entry.shown != null;
            entry.shown = status;
            entry.shownAt = now;
            if (status.getStatus().equals(PresenceInfo.OFFLINE) && wasOnline && wentOffline != null) {
                wentOffline.add(accountId);
            }
        }
        if (status.getStatus().equals(PresenceInfo.OFFLINE) && entry.connectionId == null) {
            entries.remove(accountId);
        }
    }

    private static PresenceInfo status(long accountId, Entry entry, Place place, Instant now) {
        if (place != null) {
            return new PresenceInfo(accountId, PresenceInfo.IN_GAME, place.getMode(), place.getRoomId());
        }
        boolean lobby = entry != null && (entry.connectionId != null || entry.offlineAt != null && now.isBefore(entry.offlineAt));
        if (!lobby) {
            return PresenceInfo.of(accountId, PresenceInfo.OFFLINE);
        }
        return PresenceInfo.of(accountId, entry.away ? PresenceInfo.AWAY : PresenceInfo.ONLINE);
    }

    private void link(long watcher, long friend) {
        Set<Long> own = friendsOf.get(watcher);
        if (own != null) {
            own.add(friend);
            watchersOf.computeIfAbsent(friend, k -> new HashSet<>()).add(watcher);
        }
    }

    private void unlink(long watcher, long friend) {
        Set<Long> own = friendsOf.get(watcher);
        if (own != null) {
            own.remove(friend);
        }
        Set<Long> watchers = watchersOf.get(friend);
        if (watchers != null && watchers.remove(watcher) && watchers.isEmpty()) {
            watchersOf.remove(friend);
        }
    }

    /** The account has no socket any more: it watches nobody. */
    private void unlink(long watcher) {
        Set<Long> own = friendsOf.remove(watcher);
        if (own == null) {
            return;
        }
        for (Long friend : own) {
            Set<Long> watchers = watchersOf.get(friend);
            if (watchers != null && watchers.remove(watcher) && watchers.isEmpty()) {
                watchersOf.remove(friend);
            }
        }
    }

    /** Friend news for the connects that are reading the friends of a or b. */
    private void remember(long a, long b, boolean made) {
        for (Opening opening : openings.values()) {
            if (opening.accountId == a) {
                opening.changes.add(new Change(b, made));
            } else if (opening.accountId == b) {
                opening.changes.add(new Change(a, made));
            }
        }
    }

    private void send(List<Push> pushes) {
        for (Push push : pushes) {
            sockets.push(push.getTo(), "presence", push.getPresence());
        }
    }

    private static final class Entry {
        /** The socket that counts; null = none. */
        String connectionId;
        boolean away;
        /** No socket: OFFLINE from this moment. */
        Instant offlineAt;
        /** What the watchers saw last, and when. */
        PresenceInfo shown;
        Instant shownAt;
    }

    /** A connect in progress and the friend news since it started. */
    private static final class Opening {
        final long accountId;
        final List<Change> changes = new ArrayList<>();

        Opening(long accountId) {
            this.accountId = accountId;
        }

        void applyTo(Set<Long> friends) {
            for (Change change : changes) {
                if (change.isMade()) {
                    friends.add(change.getFriend());
                } else {
                    friends.remove(change.getFriend());
                }
            }
        }
    }

    @Value
    private static class Change {
        long friend;
        boolean made;
    }

    @Value
    private static class Push {
        List<Long> to;
        PresenceInfo presence;
    }
}
