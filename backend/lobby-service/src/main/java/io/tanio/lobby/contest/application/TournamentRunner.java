package io.tanio.lobby.contest.application;

import io.tanio.common.data.Json;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.lobby.contest.domain.BracketStatus;
import io.tanio.lobby.contest.domain.Contest;
import io.tanio.lobby.contest.domain.ContestBracket;
import io.tanio.lobby.contest.domain.ContestBracketRepository;
import io.tanio.lobby.contest.domain.ContestEntry;
import io.tanio.lobby.contest.domain.ContestEntryRepository;
import io.tanio.lobby.contest.domain.ContestEntryStatus;
import io.tanio.lobby.contest.domain.ContestPrize;
import io.tanio.lobby.contest.domain.ContestPrizeRepository;
import io.tanio.lobby.contest.domain.ContestPrizes;
import io.tanio.lobby.contest.domain.ContestRepository;
import io.tanio.lobby.contest.domain.ContestRoster;
import io.tanio.lobby.contest.domain.ContestRosterRepository;
import io.tanio.lobby.contest.domain.ContestStatus;
import io.tanio.lobby.contest.domain.ContestType;
import io.tanio.lobby.contest.domain.TournamentRules;
import io.tanio.lobby.guild.application.GuildBadge;
import io.tanio.lobby.guild.application.GuildMatches;
import io.tanio.lobby.guild.application.GuildNews;
import io.tanio.lobby.guild.application.GuildsForContests;
import io.tanio.lobby.guild.application.GuildsForContests.ContestGameState;
import io.tanio.lobby.live.application.SquadService;
import io.tanio.lobby.live.application.TournamentGames;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Runs the bracket of a tournament (guild-battles.md §5.3, D186, step 5f part 2): in every run of the contest engine and after each
 * of its games, one transaction per running tournament with its lock first. In the order of the rounds, every slot:
 *
 * <ul>
 * <li>WAITING with both guilds: DUE {@link #OPEN_BEFORE} before its game; its squads open and the rosters hear CONTEST_MATCH_SOON.
 *     With a side that stays empty (its slot before was decided without a winner): the other guild goes on (a bye), or nobody</li>
 * <li>DUE: the squads start the game themselves; {@link #DECIDE_AFTER} after its time without a start, the readiness decides: the
 *     guild whose squad has 60 % of its places ready wins the game; neither: the slot is over (in the final the guild with more
 *     wins goes on); both (no room, the mode is off): they wait, and after {@link #WAIT_LIMIT} the better seed wins the game</li>
 * <li>PLAYING: when its game ended, its winner wins the game; a draw or a void game goes to the better seed (the lower seed number);
 *     a game that never started (no room) is DUE again</li>
 * </ul>
 *
 * A slot of one game is decided by it; the final by 2 wins of 3, its games {@link TournamentRules#ROUND} apart. A winner takes its
 * side in the next round, its game due at the round's time and at least {@link #GAP} after; a loser is free again. When the final
 * is decided: the places (1st, 2nd, then by the round of the loss: a semi-final loser 3rd, a quarter-final loser 5th, …), a prize
 * row for every placed guild that is still active, CLOSING; the engine pays and finishes it as every contest.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TournamentRunner {

    /** The squads of a game open this long before it is due. */
    static final Duration OPEN_BEFORE = Duration.ofMinutes(3);
    /** A slot's game is due at least this long after the slots before it were decided, and a final's next game after its last. */
    static final Duration GAP = Duration.ofMinutes(3);
    /** Squads that open later than this after their time (the engine was away) get a new due time with their full time (D190). */
    static final Duration LATE_OPEN = Duration.ofMinutes(2);
    /** From this long after the due time both squads start with 60 % of their places ready. */
    static final Duration FEWER_AFTER = Duration.ofMinutes(2);
    /** This long after the due time without a start the readiness decides. */
    static final Duration DECIDE_AFTER = Duration.ofMinutes(3);
    /** Both squads are ready but the game doesn't start this long after its due time: the better seed wins it. */
    static final Duration WAIT_LIMIT = Duration.ofMinutes(10);
    /** The final is won with 2 of its 3 games. */
    static final int FINAL_WINS = TournamentRules.FINAL_GAMES / 2 + 1;
    static final String MATCH_SOON = "CONTEST_MATCH_SOON";
    private static final int CONTESTS = 10;

    private final ContestRepository contests;
    private final ContestEntryRepository entries;
    private final ContestBracketRepository brackets;
    private final ContestRosterRepository rosters;
    private final ContestPrizeRepository prizes;
    private final GuildsForContests guilds;
    private final GuildMatches matches;
    private final SquadService squads;
    private final Json json;
    private final ApplicationEventPublisher events;
    private final Transactions transactions;
    private final Clock clock;
    /** After a restart of the lobby the squads open again: they get the full time from then on. */
    private Instant startedAt;
    private ExecutorService results;

    @PostConstruct
    void start() {
        startedAt = clock.instant();
        results = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "tournament-results");
            thread.setDaemon(true);
            return thread;
        });
    }

    @PreDestroy
    void stop() throws InterruptedException {
        results.shutdown();
        results.awaitTermination(5, TimeUnit.SECONDS);
    }

    /** What players hear when the squads of their game open: the game, its time and the other guild. */
    @Value
    public static class MatchSoon {
        long contestId;
        Map<String, String> name;
        int round;
        int slot;
        int gameNo;
        boolean finalSlot;
        Instant startsAt;
        GuildBadge opponent;
    }

    /** What a run of one tournament leaves for after its commit: the squads of the games that are due, and how much changed. */
    @Value
    static class Step {
        List<TournamentGames.Opening> openings;
        int changes;
    }

    /**
     * The engine's step: every running tournament, one transaction each; then the squads of the tournaments that don't run any more
     * close (the end, a cancel).
     *
     * @return the changes of slots
     */
    public int runDue(Instant now) {
        List<Long> running = new ArrayList<>(); // all of them: the squads of the others close below
        List<Contest> page;
        int pageNo = 0;
        do {
            page = contests.findByTypeAndStatusOrderById(ContestType.TOURNAMENT, ContestStatus.RUNNING, PageRequest.of(pageNo++, CONTESTS));
            page.forEach(c -> running.add(c.getId()));
        } while (page.size() == CONTESTS);
        int changes = 0;
        for (Long contestId : running) {
            try {
                changes += runOne(contestId, now);
            } catch (RuntimeException e) {
                log.error("Contest {}: the tournament's run failed, the next run tries again", contestId, e);
            }
        }
        for (Long contestId : squads.tournamentsWithSquads()) {
            if (!running.contains(contestId)) {
                squads.tournamentSquads(contestId, Collections.<TournamentGames.Opening>emptyList());
            }
        }
        return changes;
    }

    /**
     * After the commit of every guild match's end: a game of a tournament runs its tournament at once, on a thread of its own (a
     * write here would join the transaction that has ended). The engine's run does it if this fails.
     */
    @TransactionalEventListener
    public void matchEnded(GuildNews.MatchEnded news) {
        try {
            results.execute(() -> gameEnded(news.getGuildMatchId()));
        } catch (RejectedExecutionException e) {
            log.info("Guild match {}: the lobby stops, the next run of the tournaments sees its end", news.getGuildMatchId());
        }
    }

    void gameEnded(long guildMatchId) {
        try {
            guilds.contestGame(guildMatchId).ifPresent(game -> runOne(game.getContestId(), clock.instant()));
        } catch (RuntimeException e) {
            log.warn("Guild match {}: its tournament didn't run now, the next run does it: {}", guildMatchId, e.toString());
        }
    }

    /** One tournament, then its squads; one at a time in the lobby, so the squads follow the runs in their order. */
    synchronized int runOne(long contestId, Instant now) {
        Step step = transactions.run(() -> advance(contestId, now));
        squads.tournamentSquads(contestId, step == null ? Collections.<TournamentGames.Opening>emptyList() : step.getOpenings());
        return step == null ? 0 : step.getChanges();
    }

    /** After an admin's change: the tournament runs now. */
    public void runOne(long contestId) {
        try {
            runOne(contestId, clock.instant());
        } catch (RuntimeException e) {
            log.warn("Contest {}: the tournament didn't run after the admin's change, the next run does it: {}", contestId, e.toString());
        }
    }

    /** The admin's cancel: the squads close now (they would in the next run). */
    public void cancelled(long contestId) {
        squads.tournamentSquads(contestId, Collections.<TournamentGames.Opening>emptyList());
    }

    /**
     * The admin decides a slot that isn't decided and has both its guilds, for one of them: it goes on; an open game is VOID (ADMIN).
     * The final too is decided at once. In the caller's transaction, with its audit row; then {@link #runOne}.
     *
     * @return the voided guild match, or null
     * @throws ApiException CONTEST_NOT_FOUND, CONTEST_NOT_RUNNING, CONTEST_SLOT_NOT_FOUND, CONTEST_SLOT_DECIDED, CONTEST_SLOT_WAITING,
     *                      VALIDATION_FAILED
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long decideByAdmin(long contestId, int round, int slot, long winnerGuildId) {
        Pass p = running(contestId);
        ContestBracket b = p.find(round, slot);
        if (b.getStatus() == BracketStatus.DECIDED) {
            throw new ApiException(HttpStatus.CONFLICT, "CONTEST_SLOT_DECIDED", "The slot is decided: replay it first");
        }
        if (b.getGuildA() == null || b.getGuildB() == null) { // a slot before it is still open: decide that one
            throw new ApiException(HttpStatus.CONFLICT, "CONTEST_SLOT_WAITING", "The slot waits for its guilds: decide the slot before it");
        }
        if (!Objects.equals(b.getGuildA(), winnerGuildId) && !Objects.equals(b.getGuildB(), winnerGuildId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "winnerGuildId: " + b.getGuildA() + " or " + b.getGuildB());
        }
        Long voided = voidOpenGame(b);
        decide(p, b, winnerGuildId);
        p.finish();
        log.info("Contest {}: round {} slot {} decided by an admin for guild {}", contestId, round, slot, winnerGuildId);
        return voided;
    }

    /**
     * The admin plays a slot again from its first game, due in {@link #OPEN_BEFORE} (its squads open at once): a game that went wrong,
     * a slot decided by the readiness. Its open game is VOID (ADMIN); a winner that took its side in the next round leaves it; both
     * guilds are in the tournament again. Only a slot that has begun (it is due, plays or was decided, or a final between its games),
     * and only while the next slot hasn't (it waits for its first game). In the caller's transaction, with its audit row; then
     * {@link #runOne}.
     *
     * @return the voided guild match, or null
     * @throws ApiException CONTEST_NOT_FOUND, CONTEST_NOT_RUNNING, CONTEST_SLOT_NOT_FOUND, CONTEST_SLOT_BYE, CONTEST_SLOT_NOT_BEGUN,
     *                      CONTEST_SLOT_NEXT_BEGUN
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long replayByAdmin(long contestId, int round, int slot) {
        Pass p = running(contestId);
        ContestBracket b = p.find(round, slot);
        if (b.getGuildA() == null || b.getGuildB() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "CONTEST_SLOT_BYE", "The slot has no two guilds to play");
        }
        if (b.getStatus() == BracketStatus.WAITING && b.gameNo() == 1) { // its time stays
            throw new ApiException(HttpStatus.CONFLICT, "CONTEST_SLOT_NOT_BEGUN", "The slot hasn't begun: nothing to play again");
        }
        ContestBracket next = round < p.rounds() ? p.slot(round + 1, slot / 2) : null;
        if (next != null && (next.getStatus() != BracketStatus.WAITING || next.gameNo() > 1)) { // a final between games: its score
            throw new ApiException(HttpStatus.CONFLICT, "CONTEST_SLOT_NEXT_BEGUN", "The slot after it is " + next.getStatus() + " at game "
                    + next.gameNo() + ": it can't be played again");
        }
        Long voided = voidOpenGame(b);
        if (next != null && b.getWinnerGuildId() != null) {
            next.filled(slot % 2 == 0, null);
        }
        Instant until = p.contest.getEndsAt().plus(Tournaments.BUSY_AFTER_END);
        for (Long guildId : new TreeSet<>(Arrays.asList(b.getGuildA(), b.getGuildB()))) { // guild rows in id order
            try {
                if (!guilds.enterTournament(guildId, contestId, until, p.now)) {
                    log.info("Contest {}: guild {} of the replayed slot is gone", contestId, guildId);
                }
            } catch (ApiException e) {
                log.info("Contest {}: guild {} of the replayed slot is in another tournament now: {}", contestId, guildId, e.getMessage());
            }
        }
        b.replayed(p.now.plus(OPEN_BEFORE));
        log.info("Contest {}: round {} slot {} played again by an admin from game 1", contestId, round, slot);
        return voided;
    }

    /** Under the tournament's lock: every slot in the order of the rounds, then the losers, the end, the notices and the squads. */
    private Step advance(long contestId, Instant now) {
        Contest c = contests.lockById(contestId).orElse(null);
        if (c == null || c.getType() != ContestType.TOURNAMENT || c.getStatus() != ContestStatus.RUNNING) {
            return null;
        }
        Pass p = new Pass(c, now);
        guilds.keepInTournament(contestId, now); // a tournament late against its plan keeps its guilds busy (D190)
        for (ContestBracket b : p.all) {
            if (b.getStatus() == BracketStatus.PLAYING) {
                playing(p, b);
            } else if (b.getStatus() == BracketStatus.DUE) {
                due(p, b);
            } else if (b.getStatus() == BracketStatus.WAITING) {
                waiting(p, b);
            }
        }
        return p.finish();
    }

    private Pass running(long contestId) {
        Contest c = contests.lockById(contestId).orElseThrow(() -> Contests.notFound(contestId));
        if (c.getType() != ContestType.TOURNAMENT || c.getStatus() != ContestStatus.RUNNING) {
            throw new ApiException(HttpStatus.CONFLICT, "CONTEST_NOT_RUNNING", "The contest isn't a tournament that runs: "
                    + c.getStatus());
        }
        return new Pass(c, clock.instant());
    }

    /**
     * Its game ended: the winner wins it, else the better seed. One that never started is due again with its full time from now; so
     * is one that the lobby stored before its restart without a room (the start that made it is gone).
     */
    private void playing(Pass p, ContestBracket b) {
        Optional<ContestGameState> last = guilds.lastGame(b.getContestId(), b.getRound(), b.getSlot());
        if (!last.isPresent() || last.get().getGameNo() != b.gameNo()) {
            log.warn("Contest {}: round {} slot {} plays game {} without its guild match: due again", b.getContestId(), b.getRound(),
                    b.getSlot(), b.gameNo());
            afresh(p, b);
            return;
        }
        ContestGameState game = last.get();
        if (game.isStarting() && game.getCreatedAt().isBefore(startedAt) && guilds.voidLostStart(game.getGuildMatchId(), p.now)) {
            log.info("Contest {}: round {} slot {} game {} (guild match {}) was starting when the lobby stopped: due again",
                    b.getContestId(), b.getRound(), b.getSlot(), b.gameNo(), game.getGuildMatchId());
            afresh(p, b);
            return;
        }
        if (game.isOpen()) {
            return;
        }
        if (game.isNotStarted()) { // the lobby stopped in its start, or failed to say it didn't start
            afresh(p, b);
            return;
        }
        Long winner = game.getWinnerGuildId();
        if (winner == null) {
            log.info("Contest {}: round {} slot {} game {} (guild match {}) ended {} without a winner: the better seed wins it",
                    b.getContestId(), b.getRound(), b.getSlot(), b.gameNo(), game.getGuildMatchId(), game.getEndReason());
        }
        gameWon(p, b, winner != null ? winner : p.betterOf(b));
    }

    /**
     * A game whose start got lost: due again, at its time and at least {@link #OPEN_BEFORE} from now, so that its new squads get the
     * full time before the readiness decides; the rosters hear it again.
     */
    private void afresh(Pass p, ContestBracket b) {
        b.scheduled(later(b.getStartsAt(), p.now.plus(OPEN_BEFORE)));
        p.changes++;
        waiting(p, b);
    }

    /** No start {@link #DECIDE_AFTER} after the due time: the readiness of the squads decides. */
    private void due(Pass p, ContestBracket b) {
        Instant from = later(b.getStartsAt(), startedAt);
        if (p.now.isBefore(from.plus(DECIDE_AFTER))) {
            return;
        }
        TournamentGames.Key key = key(b);
        boolean readyA = squads.readyFor(b.getGuildA(), key) >= p.fewest;
        boolean readyB = squads.readyFor(b.getGuildB(), key) >= p.fewest;
        if (readyA && readyB) {
            if (p.now.isBefore(from.plus(WAIT_LIMIT))) {
                return;
            }
            log.warn("Contest {}: round {} slot {} game {} hasn't started {} min after its time with both squads ready: the better seed"
                    + " wins it", b.getContestId(), b.getRound(), b.getSlot(), b.gameNo(), WAIT_LIMIT.toMinutes());
            gameWon(p, b, p.betterOf(b));
        } else if (readyA || readyB) {
            log.info("Contest {}: round {} slot {} game {}: only guild {} came", b.getContestId(), b.getRound(), b.getSlot(), b.gameNo(),
                    readyA ? b.getGuildA() : b.getGuildB());
            gameWon(p, b, readyA ? b.getGuildA() : b.getGuildB());
        } else {
            log.info("Contest {}: round {} slot {} game {}: neither guild came", b.getContestId(), b.getRound(), b.getSlot(), b.gameNo());
            decide(p, b, b.getWinsA() > b.getWinsB() ? b.getGuildA() : b.getWinsB() > b.getWinsA() ? b.getGuildB() : null);
        }
    }

    /** Both guilds known: DUE when its squads open. A side that stays empty: the other guild goes on, or nobody. */
    private void waiting(Pass p, ContestBracket b) {
        if (b.getGuildA() == null || b.getGuildB() == null) {
            if (b.getRound() > 1 && p.slot(b.getRound() - 1, 2 * b.getSlot()).getStatus() == BracketStatus.DECIDED
                    && p.slot(b.getRound() - 1, 2 * b.getSlot() + 1).getStatus() == BracketStatus.DECIDED) {
                decide(p, b, b.getGuildA() != null ? b.getGuildA() : b.getGuildB());
            }
            return;
        }
        Instant opens = b.getStartsAt().minus(OPEN_BEFORE);
        if (!p.now.isBefore(opens)) {
            if (p.now.isAfter(opens.plus(LATE_OPEN))) { // the engine was away: the squads still get their full time
                b.scheduled(p.now.plus(OPEN_BEFORE));
            }
            b.due();
            p.changes++;
            p.soon.add(b);
        }
    }

    /** A game is won: the slot is decided by it (the final by 2 wins), or its next game is due a round later, at least a gap after. */
    private void gameWon(Pass p, ContestBracket b, long winner) {
        b.wonGame(Objects.equals(b.getGuildA(), winner));
        p.changes++;
        boolean isFinal = b.getRound() == p.rounds();
        if (!isFinal || Math.max(b.getWinsA(), b.getWinsB()) >= FINAL_WINS) {
            decide(p, b, b.getWinsA() > b.getWinsB() ? b.getGuildA() : b.getGuildB());
            return;
        }
        Instant byPlan = TournamentRules.roundAt(p.contest.getStartsAt(), b.getRound()).plus(TournamentRules.ROUND.multipliedBy(
                b.gameNo() - 1L));
        b.scheduled(later(byPlan, p.now.plus(GAP)));
    }

    /** The slot is over: the winner (or nobody) takes its side in the next round; the other guilds are out. */
    private void decide(Pass p, ContestBracket b, Long winner) {
        b.decided(winner, p.now);
        p.changes++;
        for (Long guildId : Arrays.asList(b.getGuildA(), b.getGuildB())) {
            if (guildId != null && !guildId.equals(winner)) {
                p.losers.add(guildId);
            }
        }
        if (b.getRound() < p.rounds() && winner != null) {
            ContestBracket next = p.slot(b.getRound() + 1, b.getSlot() / 2);
            next.filled(b.getSlot() % 2 == 0, winner);
            if (next.getGuildA() != null && next.getGuildB() != null) {
                next.scheduled(later(next.getStartsAt(), p.now.plus(GAP)));
            }
        }
    }

    /** The open game of a slot that plays: VOID (ADMIN), its squads end after the commit. A game that ended meanwhile stays. */
    private Long voidOpenGame(ContestBracket b) {
        if (b.getStatus() != BracketStatus.PLAYING) {
            return null;
        }
        List<Long> voided = matches.voidContestGames(b.getContestId(), b.getRound(), b.getSlot());
        return voided.isEmpty() ? null : voided.get(0);
    }

    private static TournamentGames.Key key(ContestBracket b) {
        return new TournamentGames.Key(b.getContestId(), b.getRound(), b.getSlot(), b.gameNo());
    }

    private static Instant later(Instant a, Instant b) {
        return a.isAfter(b) ? a : b;
    }

    /** 60 % of the places, rounded up: 3 of 5, 6 of 10. */
    static int fewest(int playersPerSide) {
        return (playersPerSide * 3 + 4) / 5;
    }

    /** One run of a tournament under its lock: its bracket, its seeds, and what the run changed. */
    private final class Pass {
        final Contest contest;
        final Instant now;
        final List<ContestBracket> all;
        final List<List<ContestBracket>> byRound = new ArrayList<>();
        final Map<Long, Integer> seeds = new HashMap<>();
        final TournamentRules rules;
        final int fewest;
        /** Out now: free again, in id order. */
        final Set<Long> losers = new TreeSet<>();
        /** DUE now: their rosters hear it. */
        final List<ContestBracket> soon = new ArrayList<>();
        int changes;

        Pass(Contest contest, Instant now) {
            this.contest = contest;
            this.now = now;
            all = brackets.findByContestIdOrderByRoundAscSlotAsc(contest.getId());
            for (ContestBracket b : all) {
                while (byRound.size() < b.getRound()) {
                    byRound.add(new ArrayList<>());
                }
                byRound.get(b.getRound() - 1).add(b);
            }
            for (ContestEntry e : entries.findByContestIdOrderByRegisteredAtAscGuildIdAsc(contest.getId())) {
                if (e.getSeed() != null) {
                    seeds.put(e.getGuildId(), e.getSeed());
                }
            }
            rules = TournamentRules.read(json.tree(contest.getRules()));
            fewest = fewest(rules.getPlayersPerSide());
        }

        int rounds() {
            return byRound.size();
        }

        ContestBracket slot(int round, int slot) {
            return byRound.get(round - 1).get(slot);
        }

        ContestBracket find(int round, int slot) {
            if (round < 1 || round > rounds() || slot < 0 || slot >= byRound.get(round - 1).size()) {
                throw new ApiException(HttpStatus.NOT_FOUND, "CONTEST_SLOT_NOT_FOUND", "The bracket has no round " + round + " slot "
                        + slot);
            }
            return slot(round, slot);
        }

        /** The guild with the better seed (the lower number). */
        long betterOf(ContestBracket b) {
            int a = seeds.getOrDefault(b.getGuildA(), Integer.MAX_VALUE);
            int other = seeds.getOrDefault(b.getGuildB(), Integer.MAX_VALUE);
            return a <= other ? b.getGuildA() : b.getGuildB();
        }

        /** The losers are free again, or the end; the notices of the slots due now; the squads of every due slot. */
        Step finish() {
            if (rounds() == 0) {
                return new Step(Collections.<TournamentGames.Opening>emptyList(), changes);
            }
            if (slot(rounds(), 0).getStatus() == BracketStatus.DECIDED) {
                end(this);
                return new Step(Collections.<TournamentGames.Opening>emptyList(), changes);
            }
            losers.forEach(guildId -> guilds.leaveTournament(guildId, contest.getId()));
            List<ContestBracket> due = all.stream().filter(b -> b.getStatus() == BracketStatus.DUE).collect(Collectors.toList());
            if (due.isEmpty()) {
                return new Step(Collections.<TournamentGames.Opening>emptyList(), changes);
            }
            Map<Long, List<Long>> roster = new HashMap<>();
            for (ContestRoster r : rosters.findByContestIdOrderByGuildIdAscSubstituteAscAccountIdAsc(contest.getId())) {
                roster.computeIfAbsent(r.getGuildId(), g -> new ArrayList<>()).add(r.getAccountId());
            }
            notifySoon(this, roster);
            List<TournamentGames.Opening> openings = new ArrayList<>();
            for (ContestBracket b : due) {
                Instant fewerFrom = later(b.getStartsAt(), startedAt).plus(FEWER_AFTER);
                for (int team = 1; team <= 2; team++) {
                    long guildId = team == 1 ? b.getGuildA() : b.getGuildB();
                    openings.add(new TournamentGames.Opening(guildId, key(b), team, rules.getPlayersPerSide(),
                            roster.getOrDefault(guildId, Collections.<Long>emptyList()), b.getStartsAt(), fewerFrom, fewest));
                }
            }
            return new Step(openings, changes);
        }
    }

    /** CONTEST_MATCH_SOON to the roster of each guild of the slots that are due now, after the commit. */
    private void notifySoon(Pass p, Map<Long, List<Long>> roster) {
        if (p.soon.isEmpty()) {
            return;
        }
        Set<Long> ids = new TreeSet<>();
        p.soon.forEach(b -> ids.addAll(Arrays.asList(b.getGuildA(), b.getGuildB())));
        Map<Long, GuildBadge> found = guilds.badges(ids);
        Map<String, String> name = name(p.contest);
        for (ContestBracket b : p.soon) {
            for (Long guildId : Arrays.asList(b.getGuildA(), b.getGuildB())) {
                List<Long> to = roster.getOrDefault(guildId, Collections.<Long>emptyList());
                if (!to.isEmpty()) {
                    events.publishEvent(new GuildNews.Notify(to, MATCH_SOON, new MatchSoon(b.getContestId(), name, b.getRound(),
                            b.getSlot(), b.gameNo(), b.getRound() == p.rounds(), b.getStartsAt(), found.get(b.opponentOf(guildId)))));
                }
            }
        }
    }

    /**
     * The final is decided: the places by the round of each guild's loss (2^(rounds − round) + 1; both finalists 2nd if the final
     * had no winner), a prize row for every placed guild that is still active (a guild that is gone is out), CLOSING, and every
     * guild of it is free again.
     */
    private void end(Pass p) {
        long contestId = p.contest.getId();
        Map<Long, Integer> places = new HashMap<>();
        for (ContestBracket b : p.all) {
            for (Long guildId : Arrays.asList(b.getGuildA(), b.getGuildB())) {
                if (guildId != null && !guildId.equals(b.getWinnerGuildId())) {
                    places.put(guildId, (1 << (p.rounds() - b.getRound())) + 1);
                }
            }
        }
        Long champion = p.slot(p.rounds(), 0).getWinnerGuildId();
        if (champion != null) {
            places.put(champion, 1);
        }
        ContestPrizes rules = ContestPrizes.read(json.tree(p.contest.getPrizes()), ContestType.TOURNAMENT);
        String box = rules.getBox() == null ? null : rules.getBox().toJson().toString();
        Set<Long> active = guilds.activeOf(places.keySet());
        List<ContestPrize> rows = new ArrayList<>();
        for (ContestEntry e : entries.findByContestIdOrderByRegisteredAtAscGuildIdAsc(contestId)) {
            if (e.getStatus() != ContestEntryStatus.ACTIVE) {
                continue;
            }
            Integer place = active.contains(e.getGuildId()) ? places.get(e.getGuildId()) : null;
            e.closed(place);
            if (place != null) {
                rows.add(ContestPrize.of(contestId, e.getGuildId(), place, rules.blue(place, null), box));
            }
        }
        prizes.saveAll(rows);
        p.contest.closing();
        guilds.endTournament(contestId);
        log.info("Contest {} (tournament): CLOSING, guild {} won, {} guilds placed", contestId, champion, rows.size());
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> name(Contest c) {
        return json.read(c.getName(), Map.class);
    }
}
