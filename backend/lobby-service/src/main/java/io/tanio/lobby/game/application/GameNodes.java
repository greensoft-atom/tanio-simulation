package io.tanio.lobby.game.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * The game-servers as the lobby sees them (lobby.md §4.3, §5): every node is asked for its status and its sessions every second,
 * each by its own thread, so a node that hangs doesn't hold up the others. After each answer the node gets the switches if it shows
 * others, and {@link InGameDirectory} gets its sessions. After {@code down-after} failed polls the node counts as down: nobody is
 * placed there, and its players count as gone.
 *
 * <p>The poll also kicks what must not play (D132): a second tank of an account that plays on another node (DUPLICATE), and a
 * banned or deleted account (BANNED, ADMIN). So a kick that failed, or came a moment too early, is repeated until it holds.
 */
@Slf4j
@Component
public class GameNodes {

    /** A node that refuses the switches is logged at most this often. */
    private static final Duration SWITCH_WARN_EVERY = Duration.ofMinutes(1);

    private final GameNodeSettings settings;
    private final NodeApi api;
    private final GameSwitchSettings switches;
    private final Clock clock;
    private final InGameDirectory directory = new InGameDirectory();
    /** By node id, in the order of the settings. Fixed after the start. */
    private final Map<Integer, NodeState> states = new LinkedHashMap<>();
    /**
     * Banned or deleted accounts → the kick reason, from AccountStatusChanged. Memory only: after a restart player-service refuses
     * their battle profile, so they get no ticket anyway (D132).
     */
    private final Map<Long, String> blocked = new ConcurrentHashMap<>();
    /**
     * Account → when the lobby last kicked it on a node (the answer had come). A node refuses the account's tickets issued in the
     * second of the kick or before (D132), so the next ticket is issued after that second. Kept {@link #KICK_KEEP}.
     */
    private final Map<Long, Instant> kickedAt = new ConcurrentHashMap<>();
    private static final Duration KICK_KEEP = Duration.ofSeconds(5);
    private ScheduledExecutorService poller;

    public GameNodes(GameNodeSettings settings, NodeApi api, GameSwitchSettings switches, Clock clock) {
        this.settings = settings;
        this.api = api;
        this.switches = switches;
        this.clock = clock;
        for (GameNodeSettings.Node n : settings.getNodes()) {
            String url = n.getUrl().endsWith("/") ? n.getUrl().substring(0, n.getUrl().length() - 1) : n.getUrl();
            if (states.put(n.getId(), new NodeState(new GameNode(n.getId(), url))) != null) {
                throw new IllegalStateException("tanio.game.nodes: the node id " + n.getId() + " is there twice");
            }
        }
    }

    @PostConstruct
    void start() {
        poller = Executors.newScheduledThreadPool(states.size(), r -> {
            Thread thread = new Thread(r, "node-poll");
            thread.setDaemon(true);
            return thread;
        });
        long every = settings.getPollEvery().toMillis();
        for (NodeState state : states.values()) {
            poller.scheduleWithFixedDelay(() -> poll(state), every, every, TimeUnit.MILLISECONDS);
        }
        log.info("Game-servers: {}, asked every {} ms", states.keySet(), every);
    }

    @PreDestroy
    void stop() throws InterruptedException {
        poller.shutdownNow();
        poller.awaitTermination(2, TimeUnit.SECONDS);
    }

    /** Asks every node now, one after the other. For tests; the timer does it in production. */
    public void pollAll() {
        for (NodeState state : states.values()) {
            poll(state);
        }
    }

    private void poll(NodeState state) {
        try {
            synchronized (state) {
                pollNow(state);
            }
        } catch (RuntimeException e) {
            log.error("Node {}: the poll failed", state.node.getId(), e); // a bug of ours; the timer must go on
        }
    }

    private void pollNow(NodeState state) {
        GameNode node = state.node;
        NodeApi.StatusReply reply;
        List<Session> sessions;
        try {
            reply = api.status(node);
            if (reply.getStatus().getNode() != node.getId()) {
                throw new NodeCallException("it answers as node " + reply.getStatus().getNode() + "; check tanio.game.nodes");
            }
            sessions = api.sessions(node);
        } catch (NodeCallException e) {
            NodeView before = state.view;
            state.view = before.failed(settings.getDownAfter());
            if (state.view.getFailures() == settings.getDownAfter()) {
                log.warn("Node {} is down: {} polls failed, the last with: {}", node.getId(), settings.getDownAfter(), e.getMessage());
                directory.nodeDown(node.getId());
            }
            return;
        }
        Instant now = clock.instant();
        boolean wasUp = state.view.isUp();
        state.view = state.view.answered(reply, now);
        NodeStatus status = reply.getStatus();
        if (!wasUp) {
            log.info("Node {} answers: {}, game data {}, {} players", node.getId(), status.getState(), status.getGameDataVersion(),
                    status.getPlayers());
        }
        List<Long> elsewhere = directory.nodeSessions(node.getId(), sessions, now);
        for (Long accountId : elsewhere) {
            log.info("Node {}: account {} plays on another node; its tank here is kicked", node.getId(), accountId);
            kickOn(node, accountId, "DUPLICATE");
        }
        for (Session s : sessions) {
            String reason = blocked.get(s.getAccountId());
            if (reason != null) {
                log.info("Node {}: account {} is blocked ({}); kicked", node.getId(), s.getAccountId(), reason);
                kickOn(node, s.getAccountId(), reason);
            }
        }
        sendSwitches(state, status.getSwitches(), now);
    }

    private void sendSwitches(NodeState state, Switches has, Instant now) {
        Switches wanted = switches.current();
        if (wanted.equals(has)) {
            return;
        }
        try {
            api.sendSwitches(state.node, wanted);
            log.info("Node {}: switches sent: {} (it had {})", state.node.getId(), wanted, has);
        } catch (NodeCallException e) {
            if (state.switchWarnedAt == null || !now.isBefore(state.switchWarnedAt.plus(SWITCH_WARN_EVERY))) {
                state.switchWarnedAt = now;
                log.warn("Node {}: the switches weren't taken: {}", state.node.getId(), e.getMessage());
            }
        }
    }

    // ---------------------------------------------------------------- for the other modules

    /** Every node, in the order of the settings. */
    public List<NodeView> nodes() {
        List<NodeView> result = new ArrayList<>(states.size());
        for (NodeState state : states.values()) {
            result.add(state.view);
        }
        return result;
    }

    public Optional<NodeView> node(int id) {
        NodeState state = states.get(id);
        return state == null ? Optional.empty() : Optional.of(state.view);
    }

    /** Where the account has a tank, or where the ticket of the last 40 s points. */
    public Optional<Place> place(long accountId) {
        return directory.find(accountId, clock.instant());
    }

    /** Every account with a tank on a node that is up. */
    public List<Place> inGame() {
        return directory.inGame();
    }

    public void ticketSigned(long accountId, GameNode node, String roomId, String mode) {
        directory.ticketSigned(accountId, node.getId(), roomId, mode, clock.instant());
    }

    /** Never throws: a node that fails gives a refusal, and the caller tries the next room. */
    public NodeApi.Reservation reserve(GameNode node, String mode, String roomId, long accountId) {
        return reserve(node, mode, roomId, Collections.singletonList(accountId), null);
    }

    /** @param withAccount joining a friend (lobby.md §10), else null */
    public NodeApi.Reservation reserve(GameNode node, String mode, String roomId, List<Long> accountIds, Long withAccount) {
        try {
            return api.reserve(node, mode, roomId, accountIds, withAccount);
        } catch (NodeCallException e) {
            log.warn("Node {}: reservation for accounts {} failed: {}", node.getId(), accountIds, e.getMessage());
            return NodeApi.Reservation.refused("NODE_FAILED");
        }
    }

    /** A guild match room (D174); never throws, as above. */
    public NodeApi.Reservation reserve(GameNode node, String mode, NodeApi.Lineup lineup) {
        try {
            return api.reserve(node, mode, lineup);
        } catch (NodeCallException e) {
            log.warn("Node {}: the room of guild match {} failed: {}", node.getId(), lineup.getGuildMatchId(), e.getMessage());
            return NodeApi.Reservation.refused("NODE_FAILED");
        }
    }

    /**
     * Ends the life of the account on one node, and voids its older tickets for that node (realtime-and-rooms.md §10).
     *
     * @param reason ADMIN, BANNED or DUPLICATE
     * @return false if the node didn't answer
     */
    public boolean kickOn(GameNode node, long accountId, String reason) {
        try {
            api.kick(node, accountId, reason);
            return true;
        } catch (NodeCallException e) {
            log.warn("Node {}: kick of account {} ({}) failed: {}", node.getId(), accountId, reason, e.getMessage());
            return false;
        } finally {
            kicked(accountId);
        }
    }

    /**
     * The issue time of a new ticket of the account: now in whole seconds (a JWT keeps no more), but after the second of the
     * account's last kick, which the node would refuse. Such a ticket says it was issued up to a second later than it was.
     */
    public Instant ticketTime(long accountId) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant kick = kickedAt.get(accountId);
        if (kick == null) {
            return now;
        }
        Instant after = kick.truncatedTo(ChronoUnit.SECONDS).plusSeconds(1);
        return after.isAfter(now) ? after : now;
    }

    private void kicked(long accountId) {
        Instant now = clock.instant();
        kickedAt.put(accountId, now);
        if (kickedAt.size() > 100) {
            kickedAt.values().removeIf(at -> at.isBefore(now.minus(KICK_KEEP)));
        }
    }

    /**
     * The account was banned or deleted: from now on it gets no ticket, every node that is up kicks it now, and the polls kick it
     * again wherever it still shows up.
     *
     * @param reason BANNED, or ADMIN for a deleted account
     */
    public KickResult block(long accountId, String reason) {
        blocked.put(accountId, reason);
        return kick(accountId, reason);
    }

    /** The ban ended. */
    public void unblock(long accountId) {
        blocked.remove(accountId);
    }

    public boolean isBlocked(long accountId) {
        return blocked.containsKey(accountId);
    }

    /**
     * Ends the life of the account on every node that is up (realtime-and-rooms.md §10, /internal/kick): the directory can be a
     * second late, and a tank may still wait on another node.
     *
     * @param reason ADMIN or BANNED
     */
    public KickResult kick(long accountId, String reason) {
        List<Integer> found = new ArrayList<>();
        List<Integer> failed = new ArrayList<>();
        for (NodeView view : nodes()) {
            if (!view.isUp()) {
                continue;
            }
            try {
                if (api.kick(view.getNode(), accountId, reason)) {
                    found.add(view.getNode().getId());
                }
            } catch (NodeCallException e) {
                log.warn("Node {}: kick of account {} failed: {}", view.getNode().getId(), accountId, e.getMessage());
                failed.add(view.getNode().getId());
            } finally {
                kicked(accountId);
            }
        }
        return new KickResult(Collections.unmodifiableList(found), Collections.unmodifiableList(failed));
    }

    /** One node: its fixed address and the newest view. */
    private static final class NodeState {
        final GameNode node;
        volatile NodeView view;
        /** Changed only by the poll of this node. */
        Instant switchWarnedAt;

        NodeState(GameNode node) {
            this.node = node;
            this.view = NodeView.unknown(node);
        }
    }
}
