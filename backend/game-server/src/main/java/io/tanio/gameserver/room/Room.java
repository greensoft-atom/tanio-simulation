package io.tanio.gameserver.room;

import io.tanio.game.data.BattleRules;
import io.tanio.game.data.GameData;
import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.MessageType;
import io.tanio.game.protocol.PacketWriter;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.Values;
import io.tanio.game.result.EndReason;
import io.tanio.game.result.LifeIds;
import io.tanio.game.result.MatchEnd;
import io.tanio.game.result.MatchPart;
import io.tanio.game.ticket.JoinTicket;
import io.tanio.gameserver.bot.Bots;
import io.tanio.gameserver.lobby.GameSwitches;
import io.tanio.gameserver.match.Lineup;
import io.tanio.gameserver.match.Match;
import io.tanio.gameserver.mode.GameMode;
import io.tanio.gameserver.mode.MatchGoal;
import io.tanio.gameserver.result.LifeResults;
import io.tanio.gameserver.sim.Simulation;
import io.tanio.gameserver.view.Leaderboard;
import io.tanio.gameserver.view.PacketBuilder;
import io.tanio.gameserver.view.RoomInfo;
import io.tanio.gameserver.view.ViewState;
import io.tanio.gameserver.world.EndedLife;
import io.tanio.gameserver.world.Profile;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import io.tanio.gameserver.world.WorldEvents;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One room: a world, its players and the tick (realtime-and-rooms.md §4, §5). Only its worker thread runs {@link #tick()}; the
 * other public methods may be called from any thread and only put a task into the inbox, which the next tick runs first. So the
 * game code has no locks.
 */
public final class Room {

    private static final Logger log = LoggerFactory.getLogger(Room.class);

    static final int GRACE_SECONDS = 30;
    static final long GRACE_TICKS = GRACE_SECONDS * Protocol.TICK_RATE;
    /** Leave in a fight: the tank stays until this long after the last damage by a tank. */
    static final long FIGHT_TICKS = 10L * Protocol.TICK_RATE;
    static final long IDLE_KICK_TICKS = 5L * 60 * Protocol.TICK_RATE;
    static final long DEAD_KICK_TICKS = 2L * 60 * Protocol.TICK_RATE;
    static final int SLOW_KICK_LAG_TICKS = 200;
    static final long EMPTY_CLOSE_TICKS = 60L * Protocol.TICK_RATE;
    static final long SEAT_HOLD_TICKS = JoinTicket.LIFETIME.getSeconds() * Protocol.TICK_RATE;
    private static final int FAILED_TICKS_TO_STOP = 3;
    private static final long SLOW_TICK_LOG_EVERY = 10L * Protocol.TICK_RATE;

    private final String id;
    private final Mode mode;
    private final RoomManager manager;
    private final Clock clock;
    private final World world;
    private final Simulation sim;
    private final Bots bots;
    private final ModeRules rules;
    private final Queue<Runnable> inbox = new ConcurrentLinkedQueue<>();
    private final Map<Long, Player> players = new HashMap<>();
    private final Player[] byTank = new Player[256];
    /** Seats held by reservations: account → until when, and for which team. */
    private final Map<Long, Hold> held = new HashMap<>();
    private final PacketWriter writer = new PacketWriter(8192);
    private final Leaderboard leaderboard = new Leaderboard();
    private final PacketBuilder packets;
    private final TickTimes tickTimes = new TickTimes(200);
    private final long slowTickNanos;
    private final List<Player> scratch = new ArrayList<>();
    /** Match rooms only (game-modes.md §8): the phases and the books of the matches, and the goal of the mode; else null. */
    private final Match match;
    private final MatchGoal goal;
    /**
     * A guild match room (guild-battles.md §2, D165, D174): the lineup of the lobby. Only its accounts enter, each on its side; one
     * match after a warm-up, then the room closes. Null in open rooms.
     */
    private final Lineup lineup;
    /** A friendly guild match (a challenge): its lives say so, and count for no quest and no board (D165, D174). */
    private final boolean friendly;
    /** A dead tank waits so long before Respawn starts its next life (the guild modes, D174); 0 elsewhere. */
    private final long respawnDelayTicks;
    /**
     * Accounts that left the room during the running match (left, lost the connection, were kicked), with their tank: each gets an
     * empty final life at the end of the match, so a guild member who left the losing team still lost (guild.md §3, D172).
     */
    private final Map<Long, Tank> departed = new LinkedHashMap<>();
    /** The last ModeState sent; a new one goes out in a tick where it differs. */
    private RoomMessages.ModeState sentModeState;

    private volatile RoomStatus status;
    private volatile boolean closed;
    /** Ticks since the room closed: its inbox still runs for a second, so late messages get an answer. */
    private int closedTicks;
    private long lastHumanTick;
    private int failedTicks;
    private long lastSlowTickLog = Long.MIN_VALUE / 2;
    private int noticeSeconds = -1;

    /** @param lineup the lineup of a guild match room; null for an open room */
    Room(String id, Mode mode, long seed, RoomManager manager, Clock clock, Lineup lineup) {
        this.id = id;
        this.mode = mode;
        this.manager = manager;
        this.clock = clock;
        this.lineup = lineup;
        this.friendly = lineup != null && lineup.isFriendly();
        GameData data = manager.gameData();
        this.rules = data.mode(mode);
        this.respawnDelayTicks = (long) rules.respawnDelaySeconds() * Protocol.TICK_RATE;
        this.world = new World(data, rules, seed);
        GameMode gameMode = GameMode.of(mode, world, lineup == null ? 0 : lineup.largestSide(), lineup == null ? null : lineup.ruleSet());
        this.sim = new Simulation(world, gameMode);
        if (rules.isMatch()) {
            if (!(gameMode instanceof MatchGoal)) {
                throw new IllegalStateException(mode + " is a match mode without a goal");
            }
            int teams = rules.getTeams().count();
            this.goal = (MatchGoal) gameMode;
            this.match = lineup == null ? new Match(rules.getMatch(), teams, goal.changesTeams(), goal.overtime())
                    : new Match(rules.getMatch(), teams, rules.getGuildMatch().getWarmUpSeconds(), lineup.guildMatchId(), goal.overtime());
        } else {
            this.match = null;
            this.goal = null;
        }
        this.bots = new Bots(world, sim);
        this.packets = new PacketBuilder(world, sim.progression(), sim.items(), leaderboard,
                new RoomInfo(id, mode.id(), (int) rules.getMapHalfSize(), data.getVersion(), GRACE_SECONDS, bases(rules),
                        world.walls.none() ? null : world.walls.message()));
        this.slowTickNanos = manager.settings().getSlowTickNanos();
        world.now = clock.instant();
        sim.fillNewWorld();
        if (lineup != null) {
            match.warmUp(world.tick, world.now, LifeIds.create(world.now));
            goal.matchStarted();
            world.peaceful = true;
            log.info("Room {}: {}, warm-up of {} s", id, lineup, rules.getGuildMatch().getWarmUpSeconds());
        }
        publishStatus();
    }

    public String id() {
        return id;
    }

    public Mode mode() {
        return mode;
    }

    public boolean isClosed() {
        return closed;
    }

    /** Closed, and the last late messages are answered: the worker drops the room. */
    boolean isGone() {
        return closed && closedTicks > Protocol.TICK_RATE;
    }

    /** The numbers of the last second; never null. */
    public RoomStatus status() {
        return status;
    }

    long seed() {
        return world.seed;
    }

    // ---------------------------------------------------------------- called from other threads: into the inbox

    /**
     * Holds a seat for 30 s for each account that has no tank here (POST /internal/reservations).
     *
     * @param onlyReturning not null while draining or with the mode closed: then every account needs a tank or a held seat here,
     *                      otherwise this is the answer
     * @param withAccount   not null when joining a friend: the friend's tank must be here. The seats are all seats of the room, as for
     *                      every reservation: the soft cap is the lobby's rule for ordinary placements
     */
    void reserve(List<Long> accounts, Reservation.Problem onlyReturning, Long withAccount, CompletableFuture<Reservation> answer) {
        inbox.add(() -> {
            if (!answer.isDone()) { // the caller gave up (ROOM_BUSY): hold nothing
                answer.complete(handleReserve(accounts, onlyReturning, withAccount));
            }
        });
    }

    /** A checked ticket for this room (game-protocol.md §2). */
    void join(Connection connection, JoinTicket ticket, boolean draining) {
        inbox.add(() -> handleJoin(connection, ticket, draining));
    }

    public void input(Connection connection, long accountId, ClientMessage.Input input) {
        inbox.add(() -> handleInput(connection, accountId, input));
    }

    public void command(Connection connection, long accountId, ClientMessage message) {
        inbox.add(() -> handleCommand(connection, accountId, message));
    }

    public void connectionLost(Connection connection, long accountId) {
        inbox.add(() -> handleConnectionLost(connection, accountId));
    }

    /** The account joins another room: its tank here leaves, a running life ends (realtime-and-rooms.md §4). */
    void moveAway(long accountId) {
        inbox.add(() -> handleMoveAway(accountId));
    }

    void kick(long accountId, Codes.Kick reason) {
        inbox.add(() -> handleKick(accountId, reason));
    }

    /** Every player gets Notice: the server stops in so many seconds. */
    void notice(int seconds) {
        inbox.add(() -> noticeSeconds = seconds);
    }

    /** Ends every life with the reason, kicks every player and closes the room (drain, shutdown). */
    void stop(EndReason reason, Codes.Kick kick) {
        inbox.add(() -> stopAll(reason, kick));
    }

    // ---------------------------------------------------------------- the tick (worker thread)

    /** One tick; an error is logged, and 3 in a row stop the room (realtime-and-rooms.md §5.7). */
    void tick() {
        if (closed) {
            runInbox();
            closedTicks++;
            return;
        }
        long start = System.nanoTime();
        try {
            step();
            failedTicks = 0;
        } catch (RuntimeException e) {
            failedTicks++;
            log.error("Room {}: tick {} failed ({} in a row; seed {})", id, world.tick, failedTicks, world.seed, e);
            safely(this::handleEndedLives);
            safely(this::startViewsAgain);
            if (failedTicks >= FAILED_TICKS_TO_STOP) {
                safely(() -> stopAll(EndReason.ROOM_ERROR, Codes.Kick.ROOM_CLOSED));
                if (!closed) {
                    close("after " + failedTicks + " failed ticks");
                }
            }
        }
        long took = System.nanoTime() - start;
        tickTimes.add(took);
        if (took > slowTickNanos && world.tick - lastSlowTickLog >= SLOW_TICK_LOG_EVERY) {
            lastSlowTickLog = world.tick;
            log.warn("Room {}: a tick took {} ms ({} tanks, {} bullets)", id, took / 1_000_000.0, world.tankCount(), world.bullets.size());
        }
    }

    private void step() {
        world.tick++;
        world.now = clock.instant();
        world.events.clear();
        runInbox();
        if (respawnDelayTicks > 0 && !closed) {
            respawnsDue();
        }
        if (match != null && !closed) {
            matchBefore();
        }
        if (!frozen()) {
            bots.think();
            sim.step();
        }
        lives();
        if (match != null && !closed && match.isRunning()) {
            matchAfter();
        }
        send();
        if (world.tick % Protocol.TICK_RATE == 0) {
            everySecond();
        }
    }

    private void runInbox() {
        Runnable task;
        while ((task = inbox.poll()) != null) {
            try {
                task.run();
            } catch (RuntimeException e) {
                log.error("Room {}: a message failed in tick {}", id, world.tick, e);
            }
        }
    }

    /** Step 12: timers of players, bots join and leave (§8), then the lives that ended → LifeEnd and results. */
    private void lives() {
        scratch.clear();
        scratch.addAll(players.values());
        for (Player p : scratch) {
            Tank tank = p.tank;
            long tick = world.tick;
            if (p.leavingInFight) {
                if (tick - tank.lastTankDamageTick >= FIGHT_TICKS) {
                    sim.lives().end(tank, EndReason.LEFT, Codes.KILLER_NONE, null);
                    remove(p, "left after the fight");
                }
            } else if (p.connection == null) {
                if (p.lostAtTick >= 0 && tick - p.lostAtTick >= GRACE_TICKS) {
                    sim.lives().end(tank, EndReason.DISCONNECTED, Codes.KILLER_NONE, null);
                    remove(p, "connection lost for " + GRACE_SECONDS + " s");
                }
            } else if (tank.alive && tick - tank.lastActivityTick >= IDLE_KICK_TICKS) {
                sim.lives().end(tank, EndReason.KICKED, Codes.KILLER_NONE, null);
                sendKick(p.connection, Codes.Kick.IDLE, "idle for 5 minutes");
                remove(p, "idle");
            } else if (!tank.alive && tick - tank.deathTick >= DEAD_KICK_TICKS) {
                sendKick(p.connection, Codes.Kick.IDLE, "dead for 2 minutes");
                remove(p, "dead without respawn");
            } else if (p.view.lag(tick) > SLOW_KICK_LAG_TICKS || !p.connection.isWritable()) {
                log.warn("Room {}: {} is too slow (lag {} ticks), kicked", id, p.connection.describe(), p.view.lag(tick));
                sendKick(p.connection, Codes.Kick.SLOW, "the connection is too slow");
                lose(p);
            }
        }
        GameSwitches switches = manager.switches();
        if (rules.hasTeams()) {
            bots.updateTeams(teamCounts(true, false), teamCounts(false, true), connectedPlayers(), switches.isBotsEnabled(),
                    switches.getBotsFillTo(), rules.getTeams());
        } else {
            bots.update(players.size(), connectedPlayers(), held.size(), switches.isBotsEnabled(), switches.getBotsFillTo(),
                    rules.getSeats());
        }
        handleEndedLives();
    }

    private int connectedPlayers() {
        int count = 0;
        for (Player p : players.values()) {
            if (p.tank.connected) {
                count++;
            }
        }
        return count;
    }

    /** Each life at most once: a life that fails here is logged and dropped, so a run after a failed tick sends no result twice. */
    private void handleEndedLives() {
        List<EndedLife> ended = world.events.endedLives;
        for (int i = 0; i < ended.size(); i++) {
            EndedLife life = ended.get(i);
            try {
                Tank tank = life.getTank();
                if (!tank.isBot()) {
                    if (match != null && match.isRunning() && life.getMatch() == null) {
                        match.lifeEnded(tank.accountId(), life.getTeam(), life.getKills(), life.getEarned());
                    }
                    manager.result(LifeResults.of(life, manager.settings().getNode(), id, mode, friendly));
                }
                Player p = byTank[tank.id];
                if (p != null && p.tank == tank) {
                    p.view.lifeEnded(life);
                }
            } catch (RuntimeException e) {
                log.error("Room {}: the end of a life of {} can't be handled", id, life.getTank(), e);
            }
        }
        ended.clear();
    }

    /**
     * After a failed tick the events of that tick were never sent (who joined, left, died, started a life). Every connected player
     * gets a Welcome packet again, with everything, so no client keeps a wrong picture (game-protocol.md §2).
     */
    private void startViewsAgain() {
        for (Player p : players.values()) {
            if (p.connection != null) {
                p.view.restart();
            }
        }
    }

    /** Step 13: one packet for every connected player. */
    private void send() {
        boolean leaderboardDue = world.tick % Leaderboard.EVERY_TICKS == 0;
        if (leaderboardDue) {
            leaderboard.update(world);
        }
        RoomMessages.ModeState state = match == null ? null : modeState();
        boolean stateChanged = state != null && !state.equals(sentModeState);
        if (stateChanged) {
            sentModeState = state;
        }
        packets.beginTick(noticeSeconds, leaderboardDue, state, stateChanged);
        noticeSeconds = -1;
        for (int i = 0; i < world.tankIds.size(); i++) {
            Player p = byTank[world.tankIds.get(i)];
            if (p == null || p.connection == null) {
                continue;
            }
            packets.write(writer, p.view, p.tank);
            p.connection.send(writer.array(), writer.size());
        }
    }

    private void everySecond() {
        held.values().removeIf(hold -> hold.until <= world.tick);
        if (!players.isEmpty() || !held.isEmpty() || lineup != null && match.isOn()) {
            // a guild match room holds no seats: an empty one waits for its starters and ends its match itself (VOID, D174)
            lastHumanTick = world.tick;
        } else if (manager.isDraining() || world.tick - lastHumanTick >= EMPTY_CLOSE_TICKS) {
            close("no player");
            return;
        }
        publishStatus();
    }

    private void publishStatus() {
        int humans = 0;
        int bots = 0;
        long levels = 0;
        List<RoomStatus.Session> sessions = new ArrayList<>(players.size());
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (tank.dominator) {
                continue; // a part of the map, not a seat
            }
            if (tank.isBot()) {
                bots++;
            } else {
                humans++;
                levels += tank.level;
                Player p = byTank[tank.id];
                sessions.add(new RoomStatus.Session(tank.accountId(), p != null && p.connection != null));
            }
        }
        List<RoomStatus.TeamCount> teams = new ArrayList<>();
        if (rules.hasTeams()) {
            int[] humansOf = teamCounts(true, false);
            int[] heldOf = teamCounts(false, true);
            int[] botsOf = new int[humansOf.length];
            for (int i = 0; i < world.tankIds.size(); i++) {
                Tank tank = world.tanks[world.tankIds.get(i)];
                if (tank.isBot() && !tank.dominator && tank.team > 0 && tank.team < botsOf.length) {
                    botsOf[tank.team]++;
                }
            }
            for (int team = 1; team < humansOf.length; team++) {
                teams.add(new RoomStatus.TeamCount(team, humansOf[team], botsOf[team], heldOf[team]));
            }
        }
        RoomStatus.MatchState matchState = match == null ? null : new RoomStatus.MatchState(match.phase().name(),
                match.secondsLeft(world.tick), match.matchId() == null ? null : match.matchId().toString(), match.lastWinner());
        status = new RoomStatus(id, mode.name(), humans, bots, held.size(), humans == 0 ? 0 : (int) (levels / humans),
                tickTimes.p99Millis(), sessions, teams, matchState);
    }

    // ---------------------------------------------------------------- match rooms (game-modes.md §8, D163, D171)

    /** The intermission of a match room: no simulation, no bots; the players see the result. */
    private boolean frozen() {
        return match != null && match.phase() == Match.Phase.INTERMISSION;
    }

    private static boolean changesTheTank(int type) {
        return type == MessageType.ADD_STAT || type == MessageType.CHOOSE_CLASS || type == MessageType.CHOOSE_BUFF
                || type == MessageType.RESPAWN || type == MessageType.USE_ITEM;
    }

    /**
     * Before the simulation. WAITING: a match starts when every team has enough connected humans; the free-play lives end with
     * MATCH_START first (results without a match part). INTERMISSION over: the next match, or WAITING without enough humans; while
     * the node drains, the room stops instead, so its players go to another node at a natural break. A guild match room: the end
     * of the warm-up, and after the end screen the room closes.
     */
    private void matchBefore() {
        if (match.phase() == Match.Phase.WARMUP) {
            if (match.warmUpIsOver(world.tick)) {
                endWarmUp();
            }
        } else if (match.phase() == Match.Phase.WAITING) {
            if (!manager.isDraining() && match.enoughHumans(connectedHumans())) {
                for (Player p : players.values()) {
                    if (p.tank.startTick < world.tick) { // a life of a join in this tick just starts again
                        sim.lives().end(p.tank, EndReason.MATCH_START, Codes.KILLER_NONE, null);
                    }
                }
                handleEndedLives();
                startMatch();
            }
        } else if (match.intermissionIsOver(world.tick)) {
            if (lineup != null) {
                finish();
            } else if (manager.isDraining()) {
                stopAll(EndReason.DRAIN, Codes.Kick.SERVER_STOP);
            } else if (match.enoughHumans(connectedHumans())) {
                startMatch();
            } else {
                match.waitForPlayers(world.tick);
                goal.matchStarted();
                newLives();
            }
        }
    }

    /** Mines of free play or the last match would wait for the new players: they go (bullets in flight are gone within 5 s). */
    private void startMatch() {
        world.mines.clear();
        match.start(world.tick, world.now, LifeIds.create(world.now));
        departed.clear();
        goal.matchStarted();
        goal.setRunning(true);
        newLives();
        log.info("Room {}: match {} started with {} players", id, match.matchId(), players.size());
    }

    /**
     * Every player starts again at level 1 at the base. A tank that joined in the intermission starts again too, without a result:
     * the world stood still, so nothing happened in that life. A player who left during a fight gets none: the room removes it.
     */
    private void newLives() {
        for (Player p : players.values()) {
            if (!p.leavingInFight) {
                sim.lives().start(p.tank, sim.lives().startLevel());
            }
        }
    }

    /**
     * The warm-up of a guild match is over (D165, D174). A side needs showUpPercent of its starters connected (5: 3, 10: 6). If two
     * sides have them, the match runs with the lives of the warm-up and its clock starts; one side alone wins by forfeit; none: VOID.
     */
    private void endWarmUp() {
        int[] connected = connectedHumans();
        int there = 0;
        int winner = Codes.TEAM_NONE;
        for (Lineup.Side side : lineup.sides()) {
            if (connected[side.getTeam()] >= lineup.needed(side.getTeam(), rules.getGuildMatch().getShowUpPercent())) {
                there++;
                winner = side.getTeam();
            }
        }
        world.peaceful = false;
        match.play(world.tick);
        goal.setRunning(true);
        if (there >= 2) {
            log.info("Room {}: guild match {} started with {} players", id, lineup.guildMatchId(), players.size());
        } else if (there == 1) {
            endMatch(MatchEnd.FORFEIT, winner);
        } else {
            endMatch(MatchEnd.VOID, Codes.TEAM_NONE);
        }
    }

    /** The end screen of a guild match is over: every player goes back to the lobby, and the room closes (D174). */
    private void finish() {
        held.clear();
        scratch.clear();
        scratch.addAll(players.values());
        for (Player p : scratch) {
            safely(() -> sim.lives().end(p.tank, EndReason.LEFT, Codes.KILLER_NONE, null)); // none: the final lives ended them
            if (p.connection != null) {
                Connection connection = p.connection;
                safely(() -> sendKick(connection, Codes.Kick.ROOM_CLOSED, "the guild match is over"));
            }
            safely(() -> remove(p, "the guild match is over"));
        }
        safely(this::handleEndedLives);
        close("the guild match is over");
    }

    /** A Respawn that came before the delay: the next life starts when it is over, if the player is connected. Not at the end screen. */
    private void respawnsDue() {
        for (Player p : players.values()) {
            if (!p.respawnWanted) {
                continue;
            }
            Tank tank = p.tank;
            if (tank.alive || frozen()) {
                p.respawnWanted = false;
            } else if (p.connection != null && world.tick - tank.deathTick >= respawnDelayTicks) {
                p.respawnWanted = false;
                sim.lives().start(tank, sim.lives().respawnLevel(tank));
            }
        }
    }

    /**
     * After the lives of the tick, while a match runs: its books, then whether it ended (the goal, a forfeit, the time limit). A tie
     * at the time limit goes into overtime if the mode has one, where the next lead wins; in a guild match a forfeit of every side is
     * VOID.
     */
    private void matchAfter() {
        match.tick(world.tick, connectedHumans());
        for (Player p : players.values()) {
            Tank tank = p.tank;
            if (tank.alive && p.connection != null && !tank.idle) {
                match.active(p.accountId(), tank.team);
            }
        }
        int winner = goal.winnerNow();
        if (winner > 0) {
            endMatch(MatchEnd.GOAL, winner);
            return;
        }
        int forfeit = match.forfeitWinner(world.tick);
        for (int team = 1; team <= rules.getTeams().count(); team++) {
            if (match.isOut(team)) {
                goal.sideOut(team); // Guild Clash: no more points, and the places put it after the sides still in (D178)
            }
        }
        if (forfeit >= 0) {
            endMatch(forfeit == Codes.TEAM_NONE && lineup != null ? MatchEnd.VOID : MatchEnd.FORFEIT, forfeit);
        } else if (match.timeIsUp()) {
            int atTime = goal.winnerAtTime();
            if (atTime > 0 || !match.goesOnInOvertime(world.tick)) {
                endMatch(MatchEnd.TIME, atTime);
            }
        }
    }

    /**
     * The match ends (D163, D171). Every player in the room gets a final life with the match part of the result: an alive tank a
     * real one (MATCH_END, also on the screen), a dead tank or a waiting one an empty one, only for ranking. The lives that ended
     * earlier in this tick count first. Then the intermission.
     */
    private void endMatch(MatchEnd reason, int winner) {
        boolean counted = counts(reason);
        try {
            handleEndedLives();
            Instant now = world.now;
            // who left during a fight goes now; its life ends with LEFT and it gets an empty final life, as everyone who left
            scratch.clear();
            scratch.addAll(players.values());
            for (Player p : scratch) {
                if (p.leavingInFight) {
                    sim.lives().end(p.tank, EndReason.LEFT, Codes.KILLER_NONE, null);
                    remove(p, "left during the fight, the match ended");
                }
            }
            handleEndedLives(); // their kills and exp count for the match
            List<EndedLife> ended = world.events.endedLives;
            scratch.clear();
            scratch.addAll(players.values());
            List<Tank> gone = departedPlayers(scratch.size());
            int finals = scratch.size() + gone.size();
            for (Player p : scratch) {
                finalLife(p, reason, winner, counted, finals, now, ended);
            }
            for (Tank tank : gone) {
                departedLife(tank, reason, winner, counted, finals, now);
            }
            handleEndedLives();
        } finally {
            // also after an error: the match is over, a second end would give second final lives
            world.mines.clear();
            departed.clear();
            match.end(world.tick, winner);
            goal.setRunning(false);
        }
        log.info("Room {}: match {} ended ({}, winner {}, {})", id, match.matchId(), reason, winner, counted ? "counted" : "not counted");
    }

    /**
     * Whether nobody or the winners win something. Never after a drain or VOID. An open room: every team had enough humans for half of
     * the match (D171). A guild match counts when it was played (also a forfeit at the end of the warm-up), unless it is friendly: a
     * challenge gives nobody anything (D165, D174).
     */
    private boolean counts(MatchEnd reason) {
        if (reason == MatchEnd.DRAIN || reason == MatchEnd.VOID) {
            return false;
        }
        return lineup != null ? !lineup.isFriendly() : match.counted();
    }

    /** The final life of a player in the room at the end; an empty one for a dead or waiting player. */
    private void finalLife(Player p, MatchEnd reason, int winner, boolean counted, int finals, Instant now, List<EndedLife> ended) {
        Tank tank = p.tank;
        long account = p.accountId();
        try {
            EndedLife life = sim.lives().end(tank, EndReason.MATCH_END, Codes.KILLER_NONE, null);
            if (life != null) {
                match.lifeEnded(account, tank.team, life.getKills(), life.getEarned());
                // Lives.end put it last
                ended.set(ended.size() - 1,
                        life.withMatch(placed(match.partOf(account, tank.team, now, reason, winner, counted, finals), reason, winner)));
            } else {
                MatchPart part = placed(match.partOf(account, tank.team, now, reason, winner, counted, finals), reason, winner);
                manager.result(LifeResults.of(EndedLife.empty(tank, now, part), manager.settings().getNode(), id, mode, friendly));
            }
        } catch (RuntimeException e) {
            log.error("Room {}: the final life of account {} in match {} failed", id, account, match.matchId(), e);
        }
    }

    /**
     * Who played in this match and left the room gets an empty final life, never qualified (game-modes.md §8): its team lost or won
     * without it. At most as many as MatchPart.MAX_PLAYERS allows next to the players in the room; the first ones to leave first.
     */
    private List<Tank> departedPlayers(int inRoom) {
        List<Tank> gone = new ArrayList<>();
        int room = MatchPart.MAX_PLAYERS - inRoom;
        for (Map.Entry<Long, Tank> e : departed.entrySet()) {
            if (players.containsKey(e.getKey()) || !match.played(e.getKey(), e.getValue().team)) {
                continue;
            }
            if (gone.size() == room) {
                log.warn("Room {}: more than {} final lives in match {}; the later ones who left get none", id, MatchPart.MAX_PLAYERS,
                        match.matchId());
                break;
            }
            gone.add(e.getValue());
        }
        return gone;
    }

    private void departedLife(Tank tank, MatchEnd reason, int winner, boolean counted, int finals, Instant now) {
        try {
            MatchPart part = placed(match.partOf(tank.accountId(), tank.team, now, reason, winner, counted, finals), reason, winner)
                    .toBuilder().qualified(false).build();
            manager.result(LifeResults.of(EndedLife.empty(tank, now, part), manager.settings().getNode(), id, mode, friendly));
        } catch (RuntimeException e) {
            log.error("Room {}: the final life of account {}, who left match {}, failed", id, tank.accountId(), match.matchId(), e);
        }
    }

    /** Guild Clash (D178): the place and the points of the part's side; nothing after VOID or DRAIN, nor in modes without places. */
    private MatchPart placed(MatchPart part, MatchEnd reason, int winner) {
        int place = reason == MatchEnd.VOID || reason == MatchEnd.DRAIN ? 0 : goal.place(part.getTeam(), winner);
        return place == 0 ? part : part.toBuilder().place(place).teamScore(goal.score(part.getTeam())).build();
    }

    /** Per team id (index 0 unused): the players with a connection. A match room has no bots; dominators aren't players. */
    private int[] connectedHumans() {
        int[] counts = new int[rules.getTeams().count() + 1];
        for (Player p : players.values()) {
            if (p.connection != null && p.tank.team > 0 && p.tank.team < counts.length) {
                counts[p.tank.team]++;
            }
        }
        return counts;
    }

    private RoomMessages.ModeState modeState() {
        int[] humans = connectedHumans();
        List<RoomMessages.TeamState> teams = new ArrayList<>(humans.length - 1);
        for (int team = 1; team < humans.length; team++) {
            if (lineup == null || lineup.hasSide(team)) { // a Guild Clash of 3 guilds: the 4th team isn't there
                teams.add(new RoomMessages.TeamState(team, humans[team], goal.score(team)));
            }
        }
        return new RoomMessages.ModeState(match.phase().code(), match.secondsLeft(world.tick), match.minHumans(), match.lastWinner(),
                Collections.unmodifiableList(teams), goal.dominators(), goal.goal());
    }

    // ---------------------------------------------------------------- inbox handlers (worker thread)

    private Reservation handleReserve(List<Long> accounts, Reservation.Problem onlyReturning, Long withAccount) {
        if (closed) {
            return Reservation.refused(Reservation.Problem.ROOM_GONE);
        }
        if (lineup != null) {
            return reserveListed(accounts);
        }
        if (withAccount != null && !players.containsKey(withAccount)) {
            return Reservation.refused(Reservation.Problem.FRIEND_GONE);
        }
        held.values().removeIf(hold -> hold.until <= world.tick);
        if (onlyReturning != null) {
            for (Long account : accounts) {
                if (!players.containsKey(account) && !held.containsKey(account)) {
                    return Reservation.refused(onlyReturning);
                }
            }
        }
        int needed = 0;
        for (Long account : accounts) {
            if (!players.containsKey(account) && !held.containsKey(account)) {
                needed++;
            }
        }
        if (players.size() + held.size() + needed > rules.getSeats()) {
            return Reservation.refused(Reservation.Problem.ROOM_FULL);
        }
        int team = rules.hasTeams() ? teamFor(accounts, withAccount) : 0;
        if (team < 0) {
            return Reservation.refused(Reservation.Problem.ROOM_FULL);
        }
        for (Long account : accounts) {
            if (!players.containsKey(account)) {
                held.put(account, new Hold(world.tick + SEAT_HOLD_TICKS, team));
            }
        }
        lastHumanTick = world.tick;
        return Reservation.held(id, clock.instant().plus(JoinTicket.LIFETIME), team);
    }

    /**
     * A guild match room (D174): every account must be on the lineup; its side is its seat for the whole match, also while the node
     * drains or the mode is switched off, so nothing is held. At the end screen the room is as good as gone.
     *
     * @return the team if all accounts are on one side, else 0
     */
    private Reservation reserveListed(List<Long> accounts) {
        if (frozen()) {
            return Reservation.refused(Reservation.Problem.ROOM_GONE);
        }
        int team = -1;
        for (Long account : accounts) {
            int side = lineup.teamOf(account);
            if (side == 0) {
                return Reservation.refused(Reservation.Problem.NOT_LISTED);
            }
            team = team < 0 || team == side ? side : 0;
        }
        lastHumanTick = world.tick;
        return Reservation.held(id, clock.instant().plus(JoinTicket.LIFETIME), Math.max(0, team));
    }

    /**
     * The team of a reservation (game-modes.md §6, D142, D151). All its accounts get the same team, so a party is never split:
     * <ol>
     * <li>accounts with tanks on two teams, or with a tank on another team than the friend of {@code withAccount}: none (−1),
     * because a tank never changes its team;</li>
     * <li>{@code withAccount}: the friend's team; else the team of an account's tank; else the team of the accounts' held seats if
     * they all have the same one (a held seat keeps its team). That team takes them up to all its seats;</li>
     * <li>else {@link #chooseTeam}, below the soft cap of a team.</li>
     * </ol>
     * The held seats of the accounts don't count as taken: they move to the chosen team.
     *
     * @return the team, or −1 if it has no room
     */
    private int teamFor(List<Long> accounts, Long withAccount) {
        int[] taken = teamCounts(true, true);
        int tankTeam = 0;
        int heldTeam = 0;
        boolean heldOnTwoTeams = false;
        int seats = 0;
        for (Long account : accounts) {
            Player p = players.get(account);
            if (p != null) {
                if (tankTeam > 0 && p.tank.team != tankTeam) {
                    return -1;
                }
                tankTeam = p.tank.team;
                continue;
            }
            seats++;
            Hold hold = held.get(account);
            if (hold != null && hold.team > 0 && hold.team < taken.length) {
                taken[hold.team]--;
                heldOnTwoTeams |= heldTeam > 0 && hold.team != heldTeam;
                heldTeam = hold.team;
            }
        }
        int team;
        if (withAccount != null) {
            team = players.get(withAccount).tank.team;
            if (tankTeam > 0 && tankTeam != team) {
                return -1;
            }
        } else {
            team = tankTeam > 0 ? tankTeam : heldOnTwoTeams ? 0 : heldTeam;
        }
        if (team > 0) { // no new seat: back to its tank, also on a team that tags (Tag) filled over its seats
            return seats == 0 || taken[team] + seats <= rules.getTeams().getSeatsPerTeam() ? team : -1;
        }
        return chooseTeam(taken, seats);
    }

    /**
     * The team for k accounts without a team yet: of the teams where all k fit below the soft cap of a team, the one with the fewest
     * humans and held seats, then the smaller sum of the battle levels of its humans, then the lower id.
     *
     * @param taken per team id: humans and held seats
     * @return the team, or −1 if none has room
     */
    private int chooseTeam(int[] taken, int k) {
        ModeRules.Teams teams = rules.getTeams();
        long[] levels = new long[taken.length];
        for (Player p : players.values()) {
            if (p.tank.team > 0 && p.tank.team < levels.length) {
                levels[p.tank.team] += p.tank.level;
            }
        }
        int best = -1;
        for (int team = 1; team < taken.length; team++) {
            if (taken[team] + k > teams.getSoftCapPerTeam()) {
                continue;
            }
            if (best < 0 || taken[team] < taken[best] || taken[team] == taken[best] && levels[team] < levels[best]) {
                best = team;
            }
        }
        return best;
    }

    /** Per team id (index 0 unused): the humans and/or the held seats. Without teams: just the unused slot. */
    private int[] teamCounts(boolean humans, boolean holds) {
        int[] counts = new int[rules.hasTeams() ? rules.getTeams().count() + 1 : 1];
        if (humans) {
            for (Player p : players.values()) {
                if (p.tank.team > 0 && p.tank.team < counts.length) {
                    counts[p.tank.team]++;
                }
            }
        }
        if (holds) {
            for (Hold hold : held.values()) {
                if (hold.team > 0 && hold.team < counts.length) {
                    counts[hold.team]++;
                }
            }
        }
        return counts;
    }

    private void handleJoin(Connection connection, JoinTicket ticket, boolean draining) {
        long account = ticket.getAccountId();
        if (closed) {
            manager.accountLeft(account, this);
            refuse(connection, Codes.Refuse.ROOM_CLOSED, "the room is closed");
            return;
        }
        Player p = players.get(account);
        if (p != null) {
            takeOver(p, connection, ticket);
            return;
        }
        Hold hold = held.remove(account);
        int team;
        if (lineup != null) { // a seat on its side for the whole match, also while the node drains (D174)
            team = lineup.teamOf(account);
            if (team == 0 || frozen()) {
                manager.accountLeft(account, this);
                refuse(connection, Codes.Refuse.ROOM_CLOSED, team == 0 ? "not on the lineup of this guild match"
                        : "the guild match is over");
                return;
            }
        } else {
            team = hold != null ? hold.team : rules.hasTeams() ? teamWithASeat() : 0;
            if (hold != null && goal != null && goal.changesTeams()) {
                int now = teamWithASeat(); // Tag: the teams may have been dealt again since the reservation
                team = now > 0 ? now : team;
            }
            if (hold == null && (draining || players.size() + held.size() >= rules.getSeats() || team < 0)) {
                manager.accountLeft(account, this);
                refuse(connection, draining ? Codes.Refuse.SERVER_STOPPING : Codes.Refuse.ROOM_CLOSED, "no seat in this room");
                return;
            }
        }
        int tankId = world.freeTankId();
        if (tankId == 0) {
            manager.accountLeft(account, this);
            refuse(connection, Codes.Refuse.ROOM_CLOSED, "no seat in this room");
            return;
        }
        boolean ours = manager.accountJoined(account, this);
        Tank tank = new Tank(tankId, profile(ticket));
        tank.team = team;
        giveItems(tank, ticket.getItems());
        tank.connected = true;
        world.addTank(tank);
        sim.lives().start(tank, sim.lives().startLevel());
        p = new Player(tank, new ViewState(world.shapes.count(), world.gems.count()), connection, world.tick);
        p.guildCommander = commands(ticket, tank);
        players.put(account, p);
        departed.remove(account);
        byTank[tankId] = p;
        log.info("Room {}: account {} joined as tank {} ({})", id, account, tankId, connection.describe());
        if (!ours) { // one tank per account (D115): a newer Hello for another room has the account, as a moveAway would say
            handleMoveAway(account);
        }
    }

    /** A join whose hold ran out: the team with the fewest humans and held seats that has a seat left, or −1. */
    private int teamWithASeat() {
        int[] taken = teamCounts(true, true);
        int best = -1;
        for (int team = 1; team < taken.length; team++) {
            if (taken[team] < rules.getTeams().getSeatsPerTeam() && (best < 0 || taken[team] < taken[best])) {
                best = team;
            }
        }
        return best;
    }

    /**
     * The equipment of the ticket: per item the uses of this visit, at most its per-match limit. Unknown codes are skipped, so a
     * newer lobby can't break a join. A takeover keeps the counts of the tank (D143).
     */
    private void giveItems(Tank tank, Map<String, Integer> items) {
        BattleRules.EquipmentRules equipment = world.battle.getEquipment();
        for (Map.Entry<String, Integer> entry : items.entrySet()) {
            BattleRules.EquipmentRules.Item item = equipment.byCode(entry.getKey());
            if (item != null) {
                tank.itemsLeft[item.getId()] = Math.max(0, Math.min(entry.getValue(), item.getPerMatch()));
                tank.itemsOffered |= 1 << item.getId();
            }
        }
    }

    private static Profile profile(JoinTicket ticket) {
        JoinTicket.Look look = ticket.getLook();
        return new Profile(ticket.getAccountId(), false, ticket.getNickname(), ticket.getTag(), ticket.getStars(), look.getAvatar(),
                look.getCannonShape(), look.getSkin(), ticket.getClassMask(), ticket.getBonusPct().toArray())
                .withGuild(ticket.getGuildId(), ticket.getGuildTag());
    }

    /** The ticket's role allows battle commands, for the guild that the tank shows. */
    private static boolean commands(JoinTicket ticket, Tank tank) {
        return ticket.isGuildCommander() && Objects.equals(ticket.getGuildId(), tank.profile.getGuildId());
    }

    /** A new connection of the same account takes the tank over, alive or dead (D115); the new ticket's role counts from now on. */
    private void takeOver(Player p, Connection connection, JoinTicket ticket) {
        if (p.connection != null && p.connection != connection) {
            sendKick(p.connection, Codes.Kick.DUPLICATE, "the account connected again");
        }
        p.connection = connection;
        p.lostAtTick = -1;
        p.leavingInFight = false;
        p.tank.connected = true;
        p.tank.inputs.clear();
        p.guildCommander = commands(ticket, p.tank);
        p.view.restart();
        held.remove(p.accountId());
        log.info("Room {}: account {} took its tank {} over ({})", id, p.accountId(), p.tank.id, connection.describe());
    }

    private void handleInput(Connection connection, long account, ClientMessage.Input input) {
        Player p = players.get(account);
        if (p != null && p.connection == connection) {
            p.tank.inputs.add(input);
            p.view.clientTick(input.getLastTick());
        }
    }

    private void handleCommand(Connection connection, long account, ClientMessage message) {
        Player p = players.get(account);
        if (p == null || p.connection != connection) {
            return;
        }
        Tank tank = p.tank;
        if (frozen() && changesTheTank(message.type())) {
            return; // the world stands still in the intermission; every player starts again at its end
        }
        switch (message.type()) {
            case MessageType.ADD_STAT: {
                ClientMessage.AddStat add = (ClientMessage.AddStat) message;
                sim.progression().addStat(tank, add.getStat(), add.getCount());
                break;
            }
            case MessageType.CHOOSE_CLASS:
                sim.progression().chooseClass(tank, ((ClientMessage.ChooseClass) message).getClassId());
                break;
            case MessageType.CHOOSE_BUFF:
                sim.progression().chooseBuff(tank, ((ClientMessage.ChooseBuff) message).getBuffId());
                break;
            case MessageType.RESPAWN:
                if (!tank.alive && rules.isRespawn()) {
                    if (world.tick - tank.deathTick >= respawnDelayTicks) {
                        sim.lives().start(tank, sim.lives().respawnLevel(tank));
                    } else {
                        p.respawnWanted = true; // the delay of a guild mode: respawnsDue starts the life when it is over
                    }
                }
                break;
            case MessageType.LEAVE:
                leave(p);
                break;
            case MessageType.PING:
                p.view.pong(((ClientMessage.Ping) message).getClientTime());
                break;
            case MessageType.RESYNC:
                p.view.requestResync();
                break;
            case MessageType.USE_ITEM:
                sim.items().use(tank, ((ClientMessage.UseItem) message).getItem());
                break;
            case MessageType.QUICK_CHAT: {
                ClientMessage.QuickChat chat = (ClientMessage.QuickChat) message;
                boolean team = chat.getChannel() == Codes.CHANNEL_TEAM;
                if (chat.getPhraseId() > 0 && (chat.getChannel() == Codes.CHANNEL_ROOM || team && tank.team > 0)) {
                    world.events.chatTank.add(tank.id);
                    world.events.chatTeam.add(tank.team);
                    world.events.chatChannel.add(chat.getChannel());
                    world.events.chatPhrase.add(chat.getPhraseId());
                }
                break;
            }
            case MessageType.EMOTE: {
                int emote = ((ClientMessage.Emote) message).getEmoteId();
                if (emote > 0) {
                    world.events.emoteTank.add(tank.id);
                    world.events.emoteId.add(emote);
                }
                break;
            }
            case MessageType.GUILD_COMMAND:
                if (p.guildCommander) {
                    guildCommand(tank, (ClientMessage.GuildCommand) message);
                }
                break;
            default:
                break;
        }
    }

    /**
     * A battle command (guild.md §4, D173): only in a team mode, only from a leader or vice of a guild (the role of the newest ticket,
     * {@link Player#guildCommander}, checked by the caller), to the guild mates on the same team. The client knows the commands from the
     * catalog, as the phrases; a point outside the map is moved to its edge. The rate limit (1 per 3 s) is the connection's.
     */
    private void guildCommand(Tank tank, ClientMessage.GuildCommand order) {
        if (tank.team == 0 || order.getCommandId() == 0) {
            return;
        }
        boolean point = (order.getFlags() & ClientMessage.GuildCommand.FLAG_POINT) != 0;
        int edge = Values.pos(rules.getMapHalfSize());
        WorldEvents e = world.events;
        e.orderTank.add(tank.id);
        e.orderTeam.add(tank.team);
        e.orderGuild.add(tank.profile.getGuildId());
        e.orderCommand.add(order.getCommandId());
        e.orderFlags.add(point ? ClientMessage.GuildCommand.FLAG_POINT : 0);
        e.orderX.add(point ? Math.max(-edge, Math.min(edge, order.getX())) : 0);
        e.orderZ.add(point ? Math.max(-edge, Math.min(edge, order.getZ())) : 0);
    }

    /** Leave: the connection closes at once; in a fight the tank stays until 10 s after the last damage (game-protocol.md §2). */
    private void leave(Player p) {
        Connection connection = p.connection;
        p.connection = null;
        p.tank.connected = false;
        p.tank.inputs.clear();
        connection.close(Codes.CLOSE_LEAVE, "leave");
        if (p.tank.alive && world.tick - p.tank.lastTankDamageTick < FIGHT_TICKS) {
            p.leavingInFight = true;
            log.info("Room {}: account {} left during a fight; the tank stays for now", id, p.accountId());
            return;
        }
        sim.lives().end(p.tank, EndReason.LEFT, Codes.KILLER_NONE, null);
        remove(p, "left");
    }

    private void handleConnectionLost(Connection connection, long account) {
        Player p = players.get(account);
        if (p != null && p.connection == connection) {
            lose(p);
        }
    }

    /** The tank stands still for 30 s; a takeover within that time continues the life. */
    private void lose(Player p) {
        log.info("Room {}: account {} lost its connection; the tank waits {} s", id, p.accountId(), GRACE_SECONDS);
        p.connection = null;
        p.lostAtTick = world.tick;
        p.tank.connected = false;
        p.tank.inputs.clear();
    }

    private void handleMoveAway(long account) {
        held.remove(account);
        Player p = players.get(account);
        if (p == null) {
            return;
        }
        sim.lives().end(p.tank, EndReason.LEFT, Codes.KILLER_NONE, null);
        if (p.connection != null) {
            sendKick(p.connection, Codes.Kick.DUPLICATE, "the account joined another room");
        }
        remove(p, "joined another room");
    }

    /** An admin kick or a ban ends the life with KICKED; DUPLICATE (the account plays on another node) ends it with LEFT. */
    private void handleKick(long account, Codes.Kick reason) {
        held.remove(account);
        Player p = players.get(account);
        if (p == null) {
            return;
        }
        boolean duplicate = reason == Codes.Kick.DUPLICATE;
        sim.lives().end(p.tank, duplicate ? EndReason.LEFT : EndReason.KICKED, Codes.KILLER_NONE, null);
        if (p.connection != null) {
            sendKick(p.connection, reason, duplicate ? "the account plays elsewhere"
                    : reason == Codes.Kick.BANNED ? "the account is banned" : "removed by an admin");
        }
        remove(p, "kicked: " + reason);
    }

    private void stopAll(EndReason reason, Codes.Kick kick) {
        if (closed) {
            return;
        }
        if (match != null && match.isOn()) {
            safely(() -> endMatch(MatchEnd.DRAIN, Codes.TEAM_NONE));
        }
        held.clear();
        scratch.clear();
        scratch.addAll(players.values());
        String text = kick == Codes.Kick.SERVER_STOP ? "the server stops" : "the room stopped after an error";
        for (Player p : scratch) {
            safely(() -> sim.lives().end(p.tank, reason, Codes.KILLER_NONE, null));
            if (p.connection != null) {
                Connection connection = p.connection;
                safely(() -> sendKick(connection, kick, text));
            }
            safely(() -> remove(p, reason.name()));
        }
        safely(this::handleEndedLives);
        close(reason.name());
    }

    /**
     * No more ticks; the manager forgets the room at once, the worker a second later. A connection that is still open (a player that
     * couldn't be removed after an error) is closed, so nothing waits for a room that no longer ticks.
     */
    private void close(String why) {
        closed = true;
        manager.roomClosed(this);
        for (Player p : players.values()) {
            if (p.connection != null) {
                Connection connection = p.connection;
                p.connection = null;
                safely(() -> connection.close(Codes.Kick.ROOM_CLOSED.closeStatus(), "the room is closed"));
            }
        }
        safely(this::publishStatus);
        log.info("Room {} closed ({}) after {} min", id, why, world.tick / (60 * Protocol.TICK_RATE));
    }

    private void remove(Player p, String why) {
        Tank tank = p.tank;
        players.remove(p.accountId());
        if (match != null && match.isRunning()) {
            departed.put(p.accountId(), tank);
        }
        byTank[tank.id] = null;
        lastHumanTick = world.tick;
        world.removeTank(tank);
        manager.accountLeft(p.accountId(), this);
        log.info("Room {}: account {} left after {} s ({})", id, p.accountId(), (world.tick - p.joinedAtTick) / Protocol.TICK_RATE, why);
    }

    // ---------------------------------------------------------------- messages that end a connection

    private void refuse(Connection connection, Codes.Refuse code, String text) {
        writer.reset();
        new RoomMessages.Refused(code.code(), text).write(writer);
        connection.send(writer.array(), writer.size());
        connection.close(code.closeStatus(), text);
    }

    private void sendKick(Connection connection, Codes.Kick reason, String text) {
        writer.reset();
        new RoomMessages.Kick(reason.code(), text).write(writer);
        connection.send(writer.array(), writer.size());
        connection.close(reason.closeStatus(), text);
    }

    private void safely(Runnable work) {
        try {
            work.run();
        } catch (RuntimeException e) {
            log.error("Room {}: cleaning up failed", id, e);
        }
    }

    // ---------------------------------------------------------------- for tests

    World world() {
        return world;
    }

    Simulation simulation() {
        return sim;
    }

    Instant now() {
        return world.now;
    }

    int playerCount() {
        return players.size();
    }

    Iterator<Player> players() {
        return players.values().iterator();
    }

    /** The bases of a team mode for Welcome, in wire units (game-protocol.md §5.1). */
    private static List<RoomMessages.Welcome.Base> bases(ModeRules rules) {
        List<RoomMessages.Welcome.Base> list = new ArrayList<>();
        if (rules.hasTeams()) {
            for (ModeRules.Base b : rules.getTeams().getBases()) {
                list.add(new RoomMessages.Welcome.Base(b.getTeam(), Values.pos(b.getMinX()), Values.pos(b.getMinZ()),
                        Values.pos(b.getMaxX()), Values.pos(b.getMaxZ())));
            }
        }
        return list;
    }

    /** A seat held by a reservation: until when, and for which team (0 without teams). */
    private static final class Hold {
        final long until;
        final int team;

        Hold(long until, int team) {
            this.until = until;
            this.team = team;
        }
    }
}
