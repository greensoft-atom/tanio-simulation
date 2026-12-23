package io.tanio.lobby.live.application;

import io.tanio.common.error.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongPredicate;
import java.util.function.LongUnaryOperator;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * The Guild War squads, in memory only (guild-battles.md §4, D175), like the parties: the lobby runs as one instance. At most one
 * squad per guild; its members are its starters. One lock for everything; every change returns an {@link Outcome}, which
 * {@link SquadService} pushes after the lock is released. The checks that need the guilds or the sockets are made there first.
 *
 * <pre>
 * FORMING ──queue──▶ QUEUED ──matched──▶ STARTING ──room open──▶ PLAYING ──match ended──▶ FORMING (only the opener ready)
 *    ▲                 │                     │
 *    └────unqueue──────┘◀────failed──────────┘ (a challenge: FORMING ──accept──▶ STARTING)
 * </pre>
 */
@Slf4j
@Component
public class SquadBook {

    /** A member whose socket is gone this long leaves the squad (not while it plays). */
    static final Duration GONE_LIMIT = Duration.ofSeconds(60);
    /** The rating gap that two queued squads may have at first; it grows by STEP every STEP_EVERY of the longer wait. */
    static final int FIRST_GAP = 100;
    static final int STEP = 50;
    static final Duration STEP_EVERY = Duration.ofSeconds(15);
    /** After this wait any other squad is good enough. */
    static final Duration ANY_AFTER = Duration.ofMinutes(2);
    /** A squad that plays this long forms again: the end of its match got lost (a guild match ends 10 min after its deadline). */
    static final Duration PLAYING_LIMIT = Duration.ofHours(1);
    /** A squad that starts this long forms again: its start hangs (a start takes well below a second; its calls time out in seconds). */
    static final Duration STARTING_LIMIT = Duration.ofMinutes(2);

    /** Why a member is no longer in a squad: the reason of squad.gone. */
    static final String LEFT = "LEFT";
    static final String KICKED = "KICKED";
    static final String OFFLINE = "OFFLINE";
    /** No longer a member of the guild. */
    static final String NOT_MEMBER = "NOT_MEMBER";
    /** The opener closed it or left it. */
    static final String CLOSED = "CLOSED";
    /** By an admin. */
    static final String BROKEN = "BROKEN";

    enum State {
        FORMING, QUEUED, STARTING, PLAYING
    }

    private final AtomicLong squadIds = new AtomicLong();
    private final Map<Long, Squad> squads = new HashMap<>();
    private final Map<Long, Squad> byGuild = new HashMap<>();
    private final Map<Long, Squad> squadOf = new HashMap<>();
    /** Members without a socket: since when. */
    private final Map<Long, Instant> goneSince = new HashMap<>();

    /** A new squad of the guild with its opener as the first member (the caller checked that the opener leads and may play). */
    synchronized Outcome open(long guildId, long opener, int size, Instant now) {
        if (byGuild.containsKey(guildId)) {
            throw refused("GUILD_SQUAD_EXISTS", "Your guild has a squad already");
        }
        Outcome outcome = new Outcome();
        leaveOld(opener, outcome);
        Squad squad = new Squad(squadIds.incrementAndGet(), guildId, opener, size, now);
        squads.put(squad.id, squad);
        byGuild.put(guildId, squad);
        add(squad, opener);
        squad.ready.add(opener); // the opener is ready from the start
        outcome.changed(squad);
        return outcome;
    }

    /** Joins the squad of the guild (the caller checked the membership): only while it forms and has a free place. */
    synchronized Outcome join(long guildId, long me) {
        Squad squad = byGuild.get(guildId);
        if (squad == null) {
            throw refused("GUILD_SQUAD_NONE", "Your guild has no squad now");
        }
        if (squad.members.contains(me)) {
            return new Outcome();
        }
        if (squad.state != State.FORMING) {
            throw busy(squad);
        }
        if (squad.members.size() >= squad.size) {
            throw refused("GUILD_SQUAD_FULL", "The squad has " + squad.size + " players");
        }
        Outcome outcome = new Outcome();
        leaveOld(me, outcome);
        add(squad, me);
        outcome.changed(squad);
        return outcome;
    }

    /** Idempotent. The opener closes the squad; while it starts, nobody leaves. */
    synchronized Outcome leave(long me) {
        Outcome outcome = new Outcome();
        Squad squad = squadOf.get(me);
        if (squad != null) {
            checkNotStarting(squad);
            remove(squad, me, LEFT, outcome);
        }
        return outcome;
    }

    synchronized Outcome kick(long opener, long member) {
        Squad squad = openedBy(opener);
        if (member == opener || !squad.members.contains(member)) {
            throw refused("VALIDATION_FAILED", "accountId: another member of the squad");
        }
        checkNotStarting(squad);
        Outcome outcome = new Outcome();
        remove(squad, member, KICKED, outcome);
        return outcome;
    }

    /** Ready or not; not ready takes a queued squad out of the queue. */
    synchronized Outcome ready(long me, boolean ready) {
        Squad squad = squadOf.get(me);
        if (squad == null) {
            throw refused("GUILD_SQUAD_NONE", "You are in no squad");
        }
        if (squad.state != State.FORMING && squad.state != State.QUEUED) {
            throw busy(squad);
        }
        if (ready) {
            squad.ready.add(me);
        } else {
            squad.ready.remove(me);
            squad.state = State.FORMING;
        }
        Outcome outcome = new Outcome();
        outcome.changed(squad);
        return outcome;
    }

    /** By the opener; not while it starts. */
    synchronized Outcome close(long opener) {
        Squad squad = openedBy(opener);
        checkNotStarting(squad);
        Outcome outcome = new Outcome();
        end(squad, CLOSED, outcome);
        return outcome;
    }

    /**
     * Into the ranked queue (the caller checked the mode, the hours and the size): full and everybody ready.
     *
     * @param rating the guild's rating now; the matcher uses it while the squad waits
     */
    synchronized Outcome queue(long opener, int rating, Instant now) {
        Squad squad = openedBy(opener);
        if (squad.state == State.QUEUED) {
            return new Outcome();
        }
        checkReady(squad, "GUILD_SQUAD_NOT_READY");
        squad.state = State.QUEUED;
        squad.queuedAt = now;
        squad.rating = rating;
        Outcome outcome = new Outcome();
        outcome.changed(squad);
        return outcome;
    }

    synchronized Outcome unqueue(long opener) {
        Squad squad = openedBy(opener);
        Outcome outcome = new Outcome();
        if (squad.state == State.QUEUED) {
            squad.state = State.FORMING;
            outcome.changed(squad);
        }
        return outcome;
    }

    /**
     * A challenge is accepted: the squads of both guilds must be full and ready (forming or queued), and of the challenge's size. Both
     * are STARTING then.
     *
     * @return the challenger's squad (Blue), then mine (Red)
     */
    synchronized Pair accept(long opener, long challengerGuildId, int size, Instant now) {
        Squad mine = openedBy(opener);
        checkReady(mine, "GUILD_SQUAD_NOT_READY");
        if (mine.size != size) {
            throw refused("GUILD_SQUAD_SIZE", "The challenge is for " + size + " players a side; your squad has " + mine.size);
        }
        Squad challenger = byGuild.get(challengerGuildId);
        if (challenger == null || challenger.size != size || !isReady(challenger)) {
            throw refused("GUILD_CHALLENGER_NOT_READY", "The guild that challenged yours has no full and ready squad of " + size
                    + " players now");
        }
        return starting(challenger, mine, now);
    }

    /**
     * Every second: a squad that starts for 2 minutes or plays for an hour forms again; members whose socket is gone for 60 s and
     * members who left the guild leave (not while their squad starts or plays: a short database error of the guild directory must
     * not end a match's squad); then the queue is matched, the longest waiting squad first: two squads whose rating gap is at most
     * 100, plus 50 for every 15 s of the longer wait, any gap after 2 minutes.
     *
     * @param online    whether an account has a socket now: the close of a replaced socket may have marked it
     * @param guildOf   the guild of an account now, 0 without one
     * @param queueOpen false when the mode is switched off or the ranked hours are over: the queued squads form again
     */
    synchronized Tick tick(Instant now, LongPredicate online, LongUnaryOperator guildOf, boolean queueOpen) {
        Outcome outcome = new Outcome();
        for (Squad squad : squads.values()) {
            if (squad.state == State.QUEUED && !queueOpen
                    || squad.state == State.PLAYING && !now.isBefore(squad.playingSince.plus(PLAYING_LIMIT))
                    || squad.state == State.STARTING && !now.isBefore(squad.startingSince.plus(STARTING_LIMIT))) {
                if (squad.state != State.QUEUED) {
                    log.warn("Squad {} of guild {} was {} since {}: it forms again", squad.id, squad.guildId, squad.state,
                            squad.state == State.PLAYING ? squad.playingSince : squad.startingSince);
                }
                formAgain(squad);
                outcome.changed(squad);
            }
        }
        List<long[]> leaving = new ArrayList<>(); // account, 1 = not a member any more
        for (Squad squad : squads.values()) {
            for (Long member : squad.members) {
                if (guildOf.applyAsLong(member) != squad.guildId) {
                    leaving.add(new long[] {member, 1});
                }
            }
        }
        Iterator<Map.Entry<Long, Instant>> gone = goneSince.entrySet().iterator();
        while (gone.hasNext()) {
            Map.Entry<Long, Instant> e = gone.next();
            if (online.test(e.getKey())) {
                gone.remove();
            } else if (!now.isBefore(e.getValue().plus(GONE_LIMIT))) {
                leaving.add(new long[] {e.getKey(), 0});
            }
        }
        for (long[] leaver : leaving) {
            Squad squad = squadOf.get(leaver[0]);
            if (squad != null && squad.state != State.STARTING && squad.state != State.PLAYING) {
                remove(squad, leaver[0], leaver[1] == 1 ? NOT_MEMBER : OFFLINE, outcome);
            }
        }
        return new Tick(outcome, queueOpen ? match(now) : Collections.<Pair>emptyList());
    }

    private List<Pair> match(Instant now) {
        List<Squad> queued = new ArrayList<>();
        for (Squad squad : squads.values()) {
            if (squad.state == State.QUEUED) {
                queued.add(squad);
            }
        }
        queued.sort((a, b) -> a.queuedAt.equals(b.queuedAt) ? Long.compare(a.id, b.id) : a.queuedAt.compareTo(b.queuedAt));
        List<Pair> pairs = new ArrayList<>();
        for (int i = 0; i < queued.size(); i++) {
            Squad first = queued.get(i);
            if (first.state != State.QUEUED) {
                continue;
            }
            long gap = allowedGap(Duration.between(first.queuedAt, now));
            for (int j = i + 1; j < queued.size(); j++) {
                Squad second = queued.get(j);
                if (second.state == State.QUEUED && Math.abs(first.rating - second.rating) <= gap) {
                    pairs.add(starting(first, second, now));
                    break;
                }
            }
        }
        return pairs;
    }

    /** The rating gap allowed after this wait of the longer waiting squad. */
    static long allowedGap(Duration wait) {
        if (wait.compareTo(ANY_AFTER) >= 0) {
            return Long.MAX_VALUE;
        }
        return FIRST_GAP + STEP * Math.max(0, wait.getSeconds() / STEP_EVERY.getSeconds());
    }

    /** The guild match of both squads is played: PLAYING. A squad that is gone meanwhile is skipped. */
    synchronized Outcome playing(Pair pair, long guildMatchId, Instant now) {
        Outcome outcome = new Outcome();
        for (Squad squad : found(pair)) {
            if (squad.state == State.STARTING) {
                squad.state = State.PLAYING;
                squad.guildMatchId = guildMatchId;
                squad.playingSince = now;
                outcome.changed(squad);
            }
        }
        return outcome;
    }

    /**
     * The start failed. The squads go back: a queued squad to the queue (it keeps its place), unless one of its members can't play;
     * those members aren't ready any more (the opener stays ready) and their squad forms again.
     *
     * @param notReady the members that can't play; empty if the failure was not theirs
     * @param toQueue  false sends both squads back to FORMING (no room, a refused challenge)
     */
    synchronized Outcome failed(Pair pair, Set<Long> notReady, boolean toQueue) {
        Outcome outcome = new Outcome();
        for (Squad squad : found(pair)) {
            if (squad.state != State.STARTING) {
                continue;
            }
            boolean hit = squad.members.stream().anyMatch(notReady::contains);
            squad.ready.removeAll(notReady);
            squad.ready.add(squad.opener);
            squad.state = toQueue && !hit && squad.wasQueued ? State.QUEUED : State.FORMING;
            outcome.changed(squad);
        }
        return outcome;
    }

    /** The guild match ended (its result, the timeout, an admin): its squads form again, with nobody ready but the opener. */
    synchronized Outcome matchEnded(long guildMatchId) {
        Outcome outcome = new Outcome();
        for (Squad squad : squads.values()) {
            if (squad.state == State.PLAYING && squad.guildMatchId == guildMatchId) {
                formAgain(squad);
                outcome.changed(squad);
            }
        }
        return outcome;
    }

    /** By an admin. @return null if there is no such squad */
    synchronized Outcome breakUp(long squadId) {
        Squad squad = squads.get(squadId);
        if (squad == null) {
            return null;
        }
        Outcome outcome = new Outcome();
        end(squad, BROKEN, outcome);
        return outcome;
    }

    synchronized void socketOpened(long accountId) {
        goneSince.remove(accountId);
    }

    synchronized void socketClosed(long accountId, Instant now) {
        if (squadOf.containsKey(accountId)) {
            goneSince.putIfAbsent(accountId, now);
        }
    }

    /** @return null if the guild has no squad */
    synchronized Snapshot ofGuild(long guildId) {
        Squad squad = byGuild.get(guildId);
        return squad == null ? null : squad.snapshot();
    }

    /** @return null without a squad */
    synchronized Snapshot of(long accountId) {
        Squad squad = squadOf.get(accountId);
        return squad == null ? null : squad.snapshot();
    }

    synchronized boolean exists(long squadId) {
        return squads.containsKey(squadId);
    }

    /** For admins: every squad, the oldest first. */
    synchronized List<Snapshot> all() {
        List<Snapshot> list = new ArrayList<>();
        for (Squad squad : squads.values()) {
            list.add(squad.snapshot());
        }
        list.sort((a, b) -> Long.compare(a.getSquadId(), b.getSquadId()));
        return list;
    }

    /** For tests: squads, guilds, members, members without a socket; all 0 when nobody is in a squad. */
    synchronized int[] sizes() {
        return new int[] {squads.size(), byGuild.size(), squadOf.size(), goneSince.size()};
    }

    /** Out of the queue or a start that hangs; after a match with nobody ready but the opener. */
    private static void formAgain(Squad squad) {
        if (squad.state == State.PLAYING) {
            squad.guildMatchId = 0;
            squad.playingSince = null;
            squad.ready.clear();
            squad.ready.add(squad.opener);
        }
        squad.state = State.FORMING;
    }

    private Pair starting(Squad blue, Squad red, Instant now) {
        for (Squad squad : new Squad[] {blue, red}) {
            squad.wasQueued = squad.state == State.QUEUED;
            squad.state = State.STARTING;
            squad.startingSince = now;
        }
        return new Pair(blue.snapshot(), red.snapshot());
    }

    private List<Squad> found(Pair pair) {
        List<Squad> list = new ArrayList<>();
        for (Snapshot s : new Snapshot[] {pair.getBlue(), pair.getRed()}) {
            Squad squad = squads.get(s.getSquadId());
            if (squad != null) {
                list.add(squad);
            }
        }
        return list;
    }

    private static boolean isReady(Squad squad) {
        return (squad.state == State.FORMING || squad.state == State.QUEUED) && squad.members.size() == squad.size
                && squad.ready.containsAll(squad.members);
    }

    private static void checkReady(Squad squad, String code) {
        if (squad.state != State.FORMING && squad.state != State.QUEUED) {
            throw busy(squad);
        }
        if (!isReady(squad)) {
            throw refused(code, "The squad needs " + squad.size + " players, all of them ready");
        }
    }

    private static void checkNotStarting(Squad squad) {
        if (squad.state == State.STARTING) {
            throw busy(squad);
        }
    }

    private Squad openedBy(long opener) {
        Squad squad = squadOf.get(opener);
        if (squad == null || squad.opener != opener) {
            throw refused("GUILD_SQUAD_NOT_OPENER", "Only the player who opened the squad may do this");
        }
        return squad;
    }

    /** A squad of another guild that the account is still in (it moved since): left first. */
    private void leaveOld(long accountId, Outcome outcome) {
        Squad old = squadOf.get(accountId);
        if (old != null) {
            checkNotStarting(old);
            remove(old, accountId, LEFT, outcome);
        }
    }

    private void add(Squad squad, long accountId) {
        squad.members.add(accountId);
        squadOf.put(accountId, squad);
    }

    /** The member leaves; a queued squad isn't full any more and forms again. The opener's leaving closes the squad. */
    private void remove(Squad squad, long accountId, String reason, Outcome outcome) {
        if (squad.opener == accountId) {
            end(squad, reason.equals(LEFT) ? CLOSED : reason, outcome);
            return;
        }
        squad.members.remove(accountId);
        squad.ready.remove(accountId);
        squadOf.remove(accountId);
        goneSince.remove(accountId);
        outcome.gone(accountId, squad.id, reason);
        if (squad.state == State.QUEUED) {
            squad.state = State.FORMING;
        }
        outcome.changed(squad);
    }

    private void end(Squad squad, String reason, Outcome outcome) {
        for (Long member : squad.members) {
            squadOf.remove(member);
            goneSince.remove(member);
            outcome.gone(member, squad.id, member == squad.opener || reason.equals(CLOSED) || reason.equals(BROKEN) ? reason : CLOSED);
        }
        squad.members.clear();
        squads.remove(squad.id);
        byGuild.remove(squad.guildId);
        outcome.ended(squad);
    }

    private static ApiException busy(Squad squad) {
        return squad.state == State.PLAYING ? refused("GUILD_SQUAD_PLAYING", "The squad plays a guild match now")
                : refused("GUILD_SQUAD_BUSY", "The squad is " + (squad.state == State.STARTING ? "starting a match" : "in the queue"));
    }

    private static ApiException refused(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    /** One squad; changed only under the lock of the book. */
    private static final class Squad {
        final long id;
        final long guildId;
        final long opener;
        final int size;
        final Instant createdAt;
        final List<Long> members = new ArrayList<>();
        final Set<Long> ready = new LinkedHashSet<>();
        State state = State.FORMING;
        Instant queuedAt;
        int rating;
        /** Whether it was queued when the start began: a failed start not of its making puts it back. */
        boolean wasQueued;
        long guildMatchId;
        Instant startingSince;
        Instant playingSince;

        Squad(long id, long guildId, long opener, int size, Instant createdAt) {
            this.id = id;
            this.guildId = guildId;
            this.opener = opener;
            this.size = size;
            this.createdAt = createdAt;
        }

        Snapshot snapshot() {
            List<Long> readyList = new ArrayList<>();
            for (Long member : members) {
                if (ready.contains(member)) {
                    readyList.add(member);
                }
            }
            return new Snapshot(id, guildId, opener, size, state.name(), Collections.unmodifiableList(new ArrayList<>(members)),
                    Collections.unmodifiableList(readyList), state == State.QUEUED ? queuedAt : null,
                    guildMatchId == 0 ? null : guildMatchId, createdAt);
        }
    }

    /** A squad as it was at one moment. Members in the order they joined, the opener first. */
    @Value
    public static class Snapshot {
        long squadId;
        long guildId;
        long opener;
        int size;
        /** FORMING, QUEUED, STARTING or PLAYING. */
        String state;
        List<Long> members;
        List<Long> ready;
        /** Only while QUEUED. */
        Instant queuedAt;
        /** Only while PLAYING. */
        Long guildMatchId;
        Instant createdAt;
    }

    /** Two squads that start a guild match: Blue (team 1) waited longer or challenged. */
    @Value
    static class Pair {
        Snapshot blue;
        Snapshot red;
    }

    /** What the timer found: the changes, and the pairs that start now. */
    @Value
    static class Tick {
        Outcome outcome;
        List<Pair> pairs;
    }

    /** What a change means for the phones. */
    static final class Outcome {
        /** Squad id → the squad after the change; only squads that still exist. */
        final Map<Long, Snapshot> changed = new HashMap<>();
        /** Accounts that are in no squad any more, with the squad and the reason. */
        final List<Gone> gone = new ArrayList<>();
        /** Squad id → guild id of the squads that ended: their guild hears squad.gone. */
        final Map<Long, Long> ended = new HashMap<>();

        void changed(Squad squad) {
            changed.put(squad.id, squad.snapshot());
        }

        void ended(Squad squad) {
            changed.remove(squad.id);
            ended.put(squad.id, squad.guildId);
        }

        void gone(long accountId, long squadId, String reason) {
            gone.add(new Gone(accountId, squadId, reason));
        }
    }

    @Value
    static class Gone {
        long accountId;
        long squadId;
        String reason;
    }
}
