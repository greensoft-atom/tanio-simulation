package io.tanio.lobby.game.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
        directory.nodeSessions(node.getId(), sessions, now);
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
        try {
            return api.reserve(node, mode, roomId, accountId);
        } catch (NodeCallException e) {
            log.warn("Node {}: reservation for account {} failed: {}", node.getId(), accountId, e.getMessage());
            return NodeApi.Reservation.refused("NODE_FAILED");
        }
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
