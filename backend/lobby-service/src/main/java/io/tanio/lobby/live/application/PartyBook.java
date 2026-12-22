package io.tanio.lobby.live.application;

import io.tanio.common.error.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongPredicate;
import lombok.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Parties and their invites, in memory only (lobby.md §10, D52, D141): the lobby runs as one instance. One lock for everything;
 * every change returns an {@link Outcome}, which {@link PartyService} pushes after the lock is released.
 *
 * <p>The checks that need the database or the sockets (a friend, online, not blocked) are made by PartyService before it calls in.
 */
@Component
public class PartyBook {

    static final int MAX_MEMBERS = 4;
    static final Duration INVITE_LIFETIME = Duration.ofSeconds(60);
    /** A member whose socket is gone this long leaves the party. */
    static final Duration GONE_LIMIT = Duration.ofSeconds(60);

    /** Why a member is no longer in a party: the reason of party.gone. */
    static final String LEFT = "LEFT";
    static final String KICKED = "KICKED";
    static final String OFFLINE = "OFFLINE";
    /** Fewer than two members were left. */
    static final String ENDED = "ENDED";
    /** By an admin. */
    static final String BROKEN = "BROKEN";
    /** The party id of an invite from a player without a party. */
    private static final long NO_PARTY = 0;

    private final AtomicLong partyIds = new AtomicLong();
    private final AtomicLong inviteIds = new AtomicLong();
    private final Map<Long, Party> parties = new HashMap<>();
    private final Map<Long, Party> partyOf = new HashMap<>();
    private final Map<Long, Invite> invites = new HashMap<>();
    /** Members without a socket: since when. */
    private final Map<Long, Instant> goneSince = new HashMap<>();

    /**
     * An invite from the leader, or from a player without a party (who leads the party that the first accepted invite makes). The
     * same invite again gets a new time. The invite belongs to the inviter's party of now: it is gone when that party ends or the
     * inviter no longer leads it.
     *
     * @param blockedWithTo whether an account blocked the invited player, or was blocked by it: nobody of the party may be
     */
    synchronized Invite invite(long from, long to, LongPredicate blockedWithTo, Instant now) {
        Party party = partyOf.get(from);
        if (party != null && party.leader != from) {
            throw refused("PARTY_NOT_LEADER", "Only the leader invites");
        }
        if (party != null && party.members.size() >= MAX_MEMBERS) {
            throw refused("PARTY_FULL", "A party has at most " + MAX_MEMBERS + " players");
        }
        if (partyOf.containsKey(to) || blockedWithTo.test(from) || party != null && anyOf(party, blockedWithTo)) {
            throw notPossible();
        }
        sweepInvites(now);
        long partyId = party == null ? NO_PARTY : party.id;
        for (Invite open : invites.values()) {
            if (open.from == from && open.to == to && open.partyId == partyId) {
                open.expiresAt = now.plus(INVITE_LIFETIME);
                return open;
            }
        }
        Invite invite = new Invite(inviteIds.incrementAndGet(), from, to, partyId, now.plus(INVITE_LIFETIME));
        invites.put(invite.id, invite);
        return invite;
    }

    /**
     * Joins the inviter's party, or makes it. A party the player was in before is left first.
     *
     * @param online        whether an account has a socket: the inviter needs one to make a new party
     * @param blockedWithMe whether an account blocked me, or was blocked by me: nobody of the party may be (a block that is older
     *                      than the invite, or than a member)
     */
    synchronized Outcome accept(long me, long inviteId, LongPredicate online, LongPredicate blockedWithMe, Instant now) {
        Invite invite = invites.get(inviteId);
        if (invite == null || invite.to != me || !now.isBefore(invite.expiresAt)) {
            throw gone();
        }
        invites.remove(inviteId);
        Party party = partyOf.get(invite.from);
        boolean stillValid = invite.partyId == NO_PARTY
                ? party == null && online.test(invite.from) && !blockedWithMe.test(invite.from)
                : party != null && party.id == invite.partyId && party.leader == invite.from && !party.members.contains(me)
                        && !anyOf(party, blockedWithMe);
        if (!stillValid) {
            throw gone();
        }
        if (party != null && party.members.size() >= MAX_MEMBERS) {
            throw refused("PARTY_FULL", "A party has at most " + MAX_MEMBERS + " players");
        }
        Outcome outcome = new Outcome();
        Party old = partyOf.get(me);
        if (old != null) {
            remove(old, me, LEFT, outcome);
        }
        if (party == null) {
            party = new Party(partyIds.incrementAndGet(), invite.from, now);
            parties.put(party.id, party);
            add(party, invite.from);
            for (Invite other : invites.values()) { // the inviter's other invites of before now belong to this party
                if (other.from == invite.from && other.partyId == NO_PARTY) {
                    other.partyId = party.id;
                }
            }
        }
        add(party, me);
        outcome.changed(party);
        return outcome;
    }

    synchronized void decline(long me, long inviteId) {
        Invite invite = invites.get(inviteId);
        if (invite == null || invite.to != me) {
            throw gone();
        }
        invites.remove(inviteId);
    }

    /** Idempotent: a player without a party changes nothing. */
    synchronized Outcome leave(long me) {
        Outcome outcome = new Outcome();
        Party party = partyOf.get(me);
        if (party != null) {
            remove(party, me, LEFT, outcome);
        }
        return outcome;
    }

    synchronized Outcome kick(long leader, long member) {
        Party party = led(leader);
        if (member == leader || !party.members.contains(member)) {
            throw refused("VALIDATION_FAILED", "accountId: another member of the party");
        }
        Outcome outcome = new Outcome();
        remove(party, member, KICKED, outcome);
        return outcome;
    }

    synchronized Outcome promote(long leader, long member) {
        Party party = led(leader);
        if (member == leader || !party.members.contains(member)) {
            throw refused("VALIDATION_FAILED", "accountId: another member of the party");
        }
        party.leader = member;
        Outcome outcome = new Outcome();
        outcome.changed(party);
        return outcome;
    }

    /** The party of its leader, as it is now (party.play). */
    synchronized Snapshot ledBy(long leader) {
        return led(leader).snapshot();
    }

    /**
     * A block between two members (lobby.md §10): if the one who blocks leads, the other one is kicked; otherwise the one who blocks
     * leaves. Invites between them are gone.
     */
    synchronized Outcome blocked(long by, long blocked) {
        invites.values().removeIf(i -> i.from == by && i.to == blocked || i.from == blocked && i.to == by);
        Outcome outcome = new Outcome();
        Party party = partyOf.get(by);
        if (party != null && party.members.contains(blocked)) {
            if (party.leader == by) {
                remove(party, blocked, KICKED, outcome);
            } else {
                remove(party, by, LEFT, outcome);
            }
        }
        return outcome;
    }

    /** By an admin. @return null if there is no such party */
    synchronized Outcome breakUp(long partyId) {
        Party party = parties.get(partyId);
        if (party == null) {
            return null;
        }
        Outcome outcome = new Outcome();
        for (Long member : party.members) {
            partyOf.remove(member);
            goneSince.remove(member);
            outcome.gone(member, partyId, BROKEN);
        }
        party.members.clear();
        parties.remove(partyId);
        return outcome;
    }

    synchronized void socketOpened(long accountId) {
        goneSince.remove(accountId);
    }

    synchronized void socketClosed(long accountId, Instant now) {
        if (partyOf.containsKey(accountId)) {
            goneSince.putIfAbsent(accountId, now);
        }
    }

    /**
     * Every second: invites that ran out are forgotten, and members whose socket is gone for 60 s leave.
     *
     * @param online whether an account has a socket now: the close of a replaced socket may have marked it
     */
    synchronized Outcome tick(Instant now, LongPredicate online) {
        sweepInvites(now);
        Outcome outcome = new Outcome();
        Iterator<Map.Entry<Long, Instant>> gone = goneSince.entrySet().iterator();
        List<Long> leaving = new ArrayList<>();
        while (gone.hasNext()) {
            Map.Entry<Long, Instant> e = gone.next();
            if (online.test(e.getKey())) {
                gone.remove();
            } else if (!now.isBefore(e.getValue().plus(GONE_LIMIT))) {
                leaving.add(e.getKey());
            }
        }
        for (Long accountId : leaving) {
            Party party = partyOf.get(accountId);
            if (party != null) {
                remove(party, accountId, OFFLINE, outcome);
            }
        }
        return outcome;
    }

    /** The other members of the account's party, for presence; empty without a party. */
    synchronized List<Long> matesOf(long accountId) {
        Party party = partyOf.get(accountId);
        if (party == null) {
            return Collections.emptyList();
        }
        List<Long> mates = new ArrayList<>(party.members);
        mates.remove(Long.valueOf(accountId));
        return mates;
    }

    /** @return null without a party */
    synchronized Snapshot of(long accountId) {
        Party party = partyOf.get(accountId);
        return party == null ? null : party.snapshot();
    }

    synchronized boolean exists(long partyId) {
        return parties.containsKey(partyId);
    }

    /** For admins: every party, the oldest first. */
    synchronized List<Snapshot> all() {
        List<Snapshot> list = new ArrayList<>();
        for (Party party : parties.values()) {
            list.add(party.snapshot());
        }
        list.sort((a, b) -> Long.compare(a.getPartyId(), b.getPartyId()));
        return list;
    }

    /** For tests: parties, members, invites, members without a socket; all 0 when nobody is in a party. */
    synchronized int[] sizes() {
        return new int[] {parties.size(), partyOf.size(), invites.size(), goneSince.size()};
    }

    private Party led(long leader) {
        Party party = partyOf.get(leader);
        if (party == null || party.leader != leader) {
            throw refused("PARTY_NOT_LEADER", "Only the leader of a party may do this");
        }
        return party;
    }

    private static boolean anyOf(Party party, LongPredicate test) {
        for (Long member : party.members) {
            if (test.test(member)) {
                return true;
            }
        }
        return false;
    }

    private void add(Party party, long accountId) {
        party.members.add(accountId);
        partyOf.put(accountId, party);
    }

    /** The member leaves; a leader passes the lead to the member who joined first; with one member left the party ends. */
    private void remove(Party party, long accountId, String reason, Outcome outcome) {
        party.members.remove(accountId);
        partyOf.remove(accountId);
        goneSince.remove(accountId);
        outcome.gone(accountId, party.id, reason);
        if (party.members.size() < 2) {
            for (Long last : party.members) {
                partyOf.remove(last);
                goneSince.remove(last);
                outcome.gone(last, party.id, ENDED);
            }
            party.members.clear();
            parties.remove(party.id);
            outcome.ended(party.id);
            return;
        }
        if (party.leader == accountId) {
            party.leader = party.members.get(0);
        }
        outcome.changed(party);
    }

    private void sweepInvites(Instant now) {
        invites.values().removeIf(i -> !now.isBefore(i.expiresAt));
    }

    private static ApiException refused(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    /** Offline, in another party, not a friend, or blocked: one code (as FRIEND_NOT_POSSIBLE), so a block stays unknown. */
    static ApiException notPossible() {
        return refused("PARTY_INVITE_NOT_POSSIBLE", "This player can't be invited now");
    }

    private static ApiException gone() {
        return refused("PARTY_INVITE_GONE", "The invite ran out, or the party is gone");
    }

    /** One party; changed only under the lock of the book. */
    private static final class Party {
        final long id;
        final Instant createdAt;
        final List<Long> members = new ArrayList<>(MAX_MEMBERS);
        long leader;

        Party(long id, long leader, Instant createdAt) {
            this.id = id;
            this.leader = leader;
            this.createdAt = createdAt;
        }

        Snapshot snapshot() {
            return new Snapshot(id, leader, Collections.unmodifiableList(new ArrayList<>(members)), createdAt);
        }
    }

    /** An open invite; partyId is the inviter's party when it was sent, or NO_PARTY until the first accept makes one. */
    static final class Invite {
        final long id;
        final long from;
        final long to;
        long partyId;
        Instant expiresAt;

        Invite(long id, long from, long to, long partyId, Instant expiresAt) {
            this.id = id;
            this.from = from;
            this.to = to;
            this.partyId = partyId;
            this.expiresAt = expiresAt;
        }
    }

    /** A party as it was at one moment. Members in the order they joined. */
    @Value
    public static class Snapshot {
        long partyId;
        long leader;
        List<Long> members;
        Instant createdAt;
    }

    /** What a change means for the phones. */
    static final class Outcome {
        /** Party id → the party after the change; only parties that still exist. */
        final Map<Long, Snapshot> changed = new HashMap<>();
        /** Accounts that are in no party any more, with the party and the reason. */
        final List<Gone> gone = new ArrayList<>();

        void changed(Party party) {
            changed.put(party.id, party.snapshot());
        }

        void ended(long partyId) {
            changed.remove(partyId);
        }

        void gone(long accountId, long partyId, String reason) {
            gone.add(new Gone(accountId, partyId, reason));
        }
    }

    @Value
    static class Gone {
        long accountId;
        long partyId;
        String reason;
    }
}
