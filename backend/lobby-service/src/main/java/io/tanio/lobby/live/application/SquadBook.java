package io.tanio.lobby.live.application;

import io.tanio.common.error.ApiException;
import io.tanio.game.data.Mode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongPredicate;
import java.util.function.LongUnaryOperator;
import java.util.stream.Collectors;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * The guild squads, in memory only (guild-battles.md §4, D175, D179), like the parties: the lobby runs as one instance. At most one
 * squad per guild; its members are its starters. A squad queues for a Guild War (GUILD_WAR, two squads by rating) or a Guild Clash
 * (GUILD_CLASH, the 4 oldest, or 3 after a wait). One lock for everything; every change returns an {@link Outcome}, which
 * {@link SquadService} pushes after the lock is released. The checks that need the guilds or the sockets are made there first.
 *
 * <p>A tournament opens the squad of a guild for a game of its bracket (D186): it has no opener (0), only the guild's roster joins,
 * it never queues; it starts with the other guild's squad of the game when both are full and ready, or, from a time on, when both
 * have 60 % of their places ready. It ends when its match ends, or when the tournament closes it.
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
    /** A Guild Clash starts with 4 squads, or with 3 when the oldest has waited this long (guild-battles.md §4). */
    static final Duration CLASH_OF_THREE_AFTER = Duration.ofSeconds(60);
    static final int CLASH_SQUADS = 4;
    /** The two squads of a tournament game try their next start this long after the last one (a failed start: no room, …). */
    static final Duration TOURNAMENT_RETRY = Duration.ofSeconds(20);
    /** A tournament squad that forms this long after its fewer-from time ends: the tournament stopped looking after it. */
    static final Duration TOURNAMENT_LIMIT = Duration.ofMinutes(20);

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
    /** A tournament game opened the guild's squad, or the tournament closed it (its game was decided or played, D186). */
    static final String CONTEST = "CONTEST";
    /** The reasons that every member of a squad that ends hears; for the others only the one who ended it, the rest hear CLOSED. */
    private static final Set<String> EVERYONE_HEARS = new HashSet<>(Arrays.asList(CLOSED, BROKEN, CONTEST));

    enum State {
        FORMING, QUEUED, STARTING, PLAYING
    }

    private final AtomicLong squadIds = new AtomicLong();
    /** Numbers the starts: a start that ends late (after the 2 minutes) never touches the squads of a newer one. */
    private long starts;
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
        if (squad.game != null && !squad.game.roster.contains(me)) {
            throw refused("GUILD_SQUAD_ROSTER", "Only the players on your guild's roster for the tournament join this squad");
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

    /** A leader or vice of the guild takes a member out of its tournament squad, to make room for a substitute (D186). */
    synchronized Outcome kickFromTournament(long guildId, long by, long member) {
        Squad squad = byGuild.get(guildId);
        if (squad == null || squad.game == null) {
            throw refused("GUILD_SQUAD_NOT_OPENER", "Only the player who opened the squad may do this");
        }
        if (member == by || !squad.members.contains(member)) {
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
     * Into the queue of the mode (the caller checked the mode, the hours and the size): full and everybody ready. A squad in the other
     * queue moves, and waits from now.
     *
     * @param mode   GUILD_WAR (the ranked queue) or GUILD_CLASH
     * @param rating the guild's rating now; the ranked matcher uses it while the squad waits
     */
    synchronized Outcome queue(long opener, Mode mode, int rating, Instant now) {
        Squad squad = openedBy(opener);
        if (squad.state == State.QUEUED && squad.mode == mode) {
            return new Outcome();
        }
        checkReady(squad, "GUILD_SQUAD_NOT_READY");
        squad.state = State.QUEUED;
        squad.mode = mode;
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
     * @return the challenger's squad (Blue), then mine (Red), for a GUILD_WAR
     */
    synchronized Group accept(long opener, long challengerGuildId, int size, Instant now) {
        Squad mine = openedBy(opener);
        checkReady(mine, "GUILD_SQUAD_NOT_READY");
        if (mine.size != size) {
            throw refused("GUILD_SQUAD_SIZE", "The challenge is for " + size + " players a side; your squad has " + mine.size);
        }
        Squad challenger = byGuild.get(challengerGuildId);
        if (challenger == null || challenger.game != null || challenger.size != size || !isReady(challenger)) {
            throw refused("GUILD_CHALLENGER_NOT_READY", "The guild that challenged yours has no full and ready squad of " + size
                    + " players now");
        }
        return starting(Mode.GUILD_WAR, Arrays.asList(challenger, mine), now);
    }

    /**
     * Every second: a squad that starts for 2 minutes or plays for an hour forms again; members whose socket is gone for 60 s and
     * members who left the guild leave (not while their squad starts or plays: a short database error of the guild directory must
     * not end a match's squad); then the queues are matched, the longest waiting squad first. Guild War: two squads whose rating gap
     * is at most 100, plus 50 for every 15 s of the longer wait, any gap after 2 minutes. Guild Clash: the 4 squads that waited
     * longest, or the 3 there are when the oldest has waited 60 s.
     *
     * @param online     whether an account has a socket now: the close of a replaced socket may have marked it
     * @param guildOf    the guild of an account now, 0 without one
     * @param openQueues the queues that are open: without the mode (switched off, or the hours are over) its squads form again
     */
    Tick tick(Instant now, LongPredicate online, LongUnaryOperator guildOf, Set<Mode> openQueues) {
        return tick(now, online, guildOf, openQueues, Integer.MAX_VALUE);
    }

    /**
     * @param queueRooms the rooms the queues may open now: the room reserve for tournament games (D188) leaves them only the free
     *                   rooms above it. At most so many groups of the queues start; the other squads wait on with their time in the
     *                   queue
     */
    synchronized Tick tick(Instant now, LongPredicate online, LongUnaryOperator guildOf, Set<Mode> openQueues, int queueRooms) {
        Outcome outcome = new Outcome();
        for (Squad squad : new ArrayList<>(squads.values())) {
            if (squad.game != null && squad.state == State.FORMING && !now.isBefore(squad.game.fewerFrom.plus(TOURNAMENT_LIMIT))) {
                log.warn("Squad {} of guild {} for tournament game {} forms since {}: it ends", squad.id, squad.guildId, squad.game.key,
                        squad.game.dueAt);
                end(squad, CONTEST, outcome);
            } else if (squad.state == State.PLAYING && squad.game != null && !now.isBefore(squad.playingSince.plus(PLAYING_LIMIT))) {
                log.warn("Squad {} of guild {} plays tournament game {} since {}: it ends", squad.id, squad.guildId, squad.game.key,
                        squad.playingSince);
                end(squad, CONTEST, outcome);
            } else if (squad.state == State.QUEUED && !openQueues.contains(squad.mode)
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
        List<Group> groups = new ArrayList<>();
        if (openQueues.contains(Mode.GUILD_WAR)) {
            matchWars(queued(Mode.GUILD_WAR), now, groups, queueRooms);
        }
        if (openQueues.contains(Mode.GUILD_CLASH)) {
            matchClashes(queued(Mode.GUILD_CLASH), now, groups, queueRooms);
        }
        matchTournamentGames(now, groups);
        return new Tick(outcome, groups);
    }

    /**
     * The two squads of a tournament game start when both are full and ready, or from their fewer-from time on when both have
     * their fewest ready: then the ready members start. Not again within {@link #TOURNAMENT_RETRY} of the last start.
     */
    private void matchTournamentGames(Instant now, List<Group> groups) {
        Map<TournamentGames.Key, Squad[]> pairs = new HashMap<>();
        for (Squad squad : squads.values()) {
            if (squad.game != null && squad.state == State.FORMING) {
                pairs.computeIfAbsent(squad.game.key, k -> new Squad[2])[squad.game.team - 1] = squad;
            }
        }
        for (Squad[] pair : pairs.values()) {
            if (pair[0] == null || pair[1] == null || tooSoon(pair[0], now) || tooSoon(pair[1], now)) {
                continue;
            }
            boolean full = isReady(pair[0]) && isReady(pair[1]);
            boolean fewer = !now.isBefore(pair[0].game.fewerFrom) && pair[0].ready.size() >= pair[0].game.fewest
                    && pair[1].ready.size() >= pair[1].game.fewest;
            if (full || fewer) {
                groups.add(starting(Mode.GUILD_WAR, Arrays.asList(pair[0], pair[1]), now));
            }
        }
    }

    private static boolean tooSoon(Squad squad, Instant now) {
        return squad.startingSince != null && now.isBefore(squad.startingSince.plus(TOURNAMENT_RETRY));
    }

    /** The queued squads of the mode, the longest waiting first. */
    private List<Squad> queued(Mode mode) {
        List<Squad> queued = squads.values().stream().filter(s -> s.state == State.QUEUED && s.mode == mode)
                .collect(Collectors.toList());
        queued.sort((a, b) -> a.queuedAt.equals(b.queuedAt) ? Long.compare(a.id, b.id) : a.queuedAt.compareTo(b.queuedAt));
        return queued;
    }

    private void matchWars(List<Squad> queued, Instant now, List<Group> groups, int rooms) {
        for (int i = 0; i < queued.size() && groups.size() < rooms; i++) {
            Squad first = queued.get(i);
            if (first.state != State.QUEUED) {
                continue;
            }
            long gap = allowedGap(Duration.between(first.queuedAt, now));
            for (int j = i + 1; j < queued.size(); j++) {
                Squad second = queued.get(j);
                if (second.state == State.QUEUED && Math.abs(first.rating - second.rating) <= gap) {
                    groups.add(starting(Mode.GUILD_WAR, Arrays.asList(first, second), now));
                    break;
                }
            }
        }
    }

    /** Groups of 4 in the order of their wait; the 3 that are left start when the first of them has waited long enough. */
    private void matchClashes(List<Squad> queued, Instant now, List<Group> groups, int rooms) {
        int next = 0;
        while (queued.size() - next >= CLASH_SQUADS && groups.size() < rooms) {
            groups.add(starting(Mode.GUILD_CLASH, queued.subList(next, next + CLASH_SQUADS), now));
            next += CLASH_SQUADS;
        }
        if (queued.size() - next == CLASH_SQUADS - 1 && groups.size() < rooms
                && !now.isBefore(queued.get(next).queuedAt.plus(CLASH_OF_THREE_AFTER))) {
            groups.add(starting(Mode.GUILD_CLASH, queued.subList(next, queued.size()), now));
        }
    }

    /** The rating gap allowed after this wait of the longer waiting squad. */
    static long allowedGap(Duration wait) {
        if (wait.compareTo(ANY_AFTER) >= 0) {
            return Long.MAX_VALUE;
        }
        return FIRST_GAP + STEP * Math.max(0, wait.getSeconds() / STEP_EVERY.getSeconds());
    }

    /** The start may still go on: every squad of the group is there, in this start, and STARTING (not over its 2 minutes). */
    synchronized boolean isStarting(Group group) {
        List<Squad> found = found(group);
        return found.size() == group.getSquads().size() && found.stream().allMatch(s -> s.state == State.STARTING);
    }

    /** The guild match of the squads is played: PLAYING. A squad that is gone or formed again meanwhile is skipped. */
    synchronized Outcome playing(Group group, long guildMatchId, Instant now) {
        Outcome outcome = new Outcome();
        for (Squad squad : found(group)) {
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
     * The start failed. The squads go back: a queued squad to its queue (it keeps its place), unless one of its members can't play;
     * those members aren't ready any more (the opener stays ready) and their squad forms again.
     *
     * @param notReady the members that can't play; empty if the failure was not theirs
     * @param toQueue  false sends every squad back to FORMING (no room, a refused challenge)
     */
    synchronized Outcome failed(Group group, Set<Long> notReady, boolean toQueue) {
        Outcome outcome = new Outcome();
        for (Squad squad : found(group)) {
            if (squad.state != State.STARTING) {
                continue;
            }
            boolean hit = squad.members.stream().anyMatch(notReady::contains);
            squad.ready.removeAll(notReady);
            if (squad.game == null) {
                squad.ready.add(squad.opener);
            }
            if (toQueue && !hit && squad.queuedFor != null) {
                squad.state = State.QUEUED; // its own queue: a squad of the clash queue may have started a challenge
                squad.mode = squad.queuedFor;
            } else {
                squad.state = State.FORMING;
            }
            outcome.changed(squad);
        }
        return outcome;
    }

    /**
     * The guild match ended (its result, the timeout, an admin): its squads form again, with nobody ready but the opener; a
     * tournament squad ends (the tournament opens the next game's).
     */
    synchronized Outcome matchEnded(long guildMatchId) {
        Outcome outcome = new Outcome();
        for (Squad squad : new ArrayList<>(squads.values())) {
            if (squad.state == State.PLAYING && squad.guildMatchId == guildMatchId) {
                if (squad.game != null) {
                    end(squad, CONTEST, outcome);
                } else {
                    formAgain(squad);
                    outcome.changed(squad);
                }
            }
        }
        return outcome;
    }

    /**
     * The squad of a tournament game (D186). The guild's squad that forms or queues closes for it (CONTEST); one that starts or plays
     * a match stays, and the tournament tries again in its next run. Again for the same game changes nothing.
     *
     * @return null if the guild's squad starts or plays now
     */
    synchronized Outcome openForTournament(TournamentGames.Opening opening, Instant now) {
        Outcome outcome = new Outcome();
        Squad old = byGuild.get(opening.getGuildId());
        if (old != null) {
            if (old.game != null && old.game.key.equals(opening.getKey())) {
                if (!old.game.dueAt.equals(opening.getDueAt()) || !old.game.fewerFrom.equals(opening.getFewerFrom())) {
                    old.game = new Game(opening); // the same game at a new time (a replay, a lost start): the new times count
                    outcome.changed(old);
                }
                return outcome;
            }
            if (old.state == State.STARTING || old.state == State.PLAYING) {
                return null;
            }
            end(old, CONTEST, outcome);
        }
        Squad squad = new Squad(squadIds.incrementAndGet(), opening.getGuildId(), 0, opening.getSize(), now, new Game(opening));
        squads.put(squad.id, squad);
        byGuild.put(squad.guildId, squad);
        outcome.changed(squad);
        return outcome;
    }

    /** The tournament's squads that form for a game not in keep end (CONTEST): it was decided, or the tournament ended. */
    synchronized Outcome closeTournament(long contestId, Set<TournamentGames.Key> keep) {
        Outcome outcome = new Outcome();
        for (Squad squad : new ArrayList<>(squads.values())) {
            if (squad.game != null && squad.game.key.getContestId() == contestId && squad.state == State.FORMING
                    && !keep.contains(squad.game.key)) {
                end(squad, CONTEST, outcome);
            }
        }
        return outcome;
    }

    /** The tournaments that have squads now. */
    synchronized Set<Long> tournaments() {
        Set<Long> ids = new HashSet<>();
        for (Squad squad : squads.values()) {
            if (squad.game != null) {
                ids.add(squad.game.key.getContestId());
            }
        }
        return ids;
    }

    /** The ready members of the guild's squad for the tournament game; 0 without one. */
    synchronized int readyFor(long guildId, TournamentGames.Key key) {
        Squad squad = byGuild.get(guildId);
        return squad != null && squad.game != null && squad.game.key.equals(key) ? squad.ready.size() : 0;
    }

    /** The guild checked in to a tournament (D186): its queued squad leaves the queue. */
    synchronized Outcome unqueueGuild(long guildId) {
        Outcome outcome = new Outcome();
        Squad squad = byGuild.get(guildId);
        if (squad != null && squad.state == State.QUEUED) {
            squad.state = State.FORMING;
            outcome.changed(squad);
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
            if (squad.game == null) {
                squad.ready.add(squad.opener);
            }
        }
        squad.state = State.FORMING;
    }

    /** @param inTeamOrder Blue first */
    private Group starting(Mode mode, List<Squad> inTeamOrder, Instant now) {
        long start = ++starts;
        List<Snapshot> list = new ArrayList<>();
        for (Squad squad : inTeamOrder) {
            squad.queuedFor = squad.state == State.QUEUED ? squad.mode : null;
            squad.state = State.STARTING;
            squad.mode = mode;
            squad.start = start;
            squad.startingSince = now;
            list.add(squad.snapshot());
        }
        Squad first = inTeamOrder.get(0);
        return new Group(start, mode, first.game == null ? null : first.game.key, Collections.unmodifiableList(list));
    }

    /** The squads of the group that still exist and are still in its start (not formed again and started anew). */
    private List<Squad> found(Group group) {
        List<Squad> list = new ArrayList<>();
        for (Snapshot s : group.getSquads()) {
            Squad squad = squads.get(s.getSquadId());
            if (squad != null && squad.start == group.getStart()) {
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
            outcome.gone(member, squad.id, member == squad.opener || EVERYONE_HEARS.contains(reason) ? reason : CLOSED);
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
        /** The queue or the match: GUILD_WAR or GUILD_CLASH; kept while it forms (a failed start may put it back), not shown then. */
        Mode mode;
        Instant queuedAt;
        int rating;
        /** The queue it was in when the start began, else null: a failed start not of its making puts it back there. */
        Mode queuedFor;
        /** The number of its last start (Group.start). */
        long start;
        long guildMatchId;
        Instant startingSince;
        Instant playingSince;
        /** A tournament game's squad (D186), else null; its times change when its game gets a new time. */
        Game game;

        Squad(long id, long guildId, long opener, int size, Instant createdAt) {
            this(id, guildId, opener, size, createdAt, null);
        }

        Squad(long id, long guildId, long opener, int size, Instant createdAt, Game game) {
            this.id = id;
            this.guildId = guildId;
            this.opener = opener;
            this.size = size;
            this.createdAt = createdAt;
            this.game = game;
        }

        Snapshot snapshot() {
            List<Long> readyList = new ArrayList<>();
            for (Long member : members) {
                if (ready.contains(member)) {
                    readyList.add(member);
                }
            }
            return new Snapshot(id, guildId, opener, size, state.name(), state == State.FORMING ? null : mode,
                    Collections.unmodifiableList(new ArrayList<>(members)), Collections.unmodifiableList(readyList),
                    state == State.QUEUED ? queuedAt : null,
                    guildMatchId == 0 ? null : guildMatchId, createdAt, game == null ? null : game.key,
                    game == null ? null : game.dueAt);
        }
    }

    /** What a tournament squad is for: the game, its side (1 = A, Blue), who may join, and the times of its start. */
    private static final class Game {
        final TournamentGames.Key key;
        final int team;
        final Set<Long> roster;
        final Instant dueAt;
        final Instant fewerFrom;
        final int fewest;

        Game(TournamentGames.Opening o) {
            key = o.getKey();
            team = o.getTeam();
            roster = new HashSet<>(o.getRoster());
            dueAt = o.getDueAt();
            fewerFrom = o.getFewerFrom();
            fewest = o.getFewest();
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
        /** The queue or the match (GUILD_WAR, GUILD_CLASH); null while FORMING. */
        Mode mode;
        List<Long> members;
        List<Long> ready;
        /** Only while QUEUED. */
        Instant queuedAt;
        /** Only while PLAYING. */
        Long guildMatchId;
        Instant createdAt;
        /** A tournament squad's game (D186), else null. */
        TournamentGames.Key game;
        /** A tournament squad: when its game is due. */
        Instant dueAt;
    }

    /**
     * The squads that start a guild match, in team order: Blue (team 1) waited longest or challenged, then Red, Green and Purple. 2
     * in a Guild War, 3 or 4 in a Guild Clash.
     */
    @Value
    static class Group {
        /** The number of this start. */
        long start;
        Mode mode;
        /** A tournament game (side A's squad first), else null. */
        TournamentGames.Key game;
        List<Snapshot> squads;
    }

    /** What the timer found: the changes, and the groups that start now. */
    @Value
    static class Tick {
        Outcome outcome;
        List<Group> groups;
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
