package io.tanio.gameserver.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.data.RuleSet;
import io.tanio.game.protocol.Codes;
import io.tanio.game.result.LifeResult;
import io.tanio.gameserver.lobby.GameSwitches;
import io.tanio.gameserver.match.Lineup;
import io.tanio.gameserver.result.ResultSpool;
import io.tanio.gameserver.room.Reservation;
import io.tanio.gameserver.room.RoomManager;
import io.tanio.gameserver.room.RoomStatus;
import io.tanio.gameserver.room.WorkerStatus;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import lombok.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The endpoints of /internal/** (realtime-and-rooms.md §10) without HTTP details: {@code net} checks the token and calls
 * {@link #handle}. Errors have the format of all services: {"error": {"code", "message", "requestId"}}.
 */
public final class InternalApi {

    private static final Logger log = LoggerFactory.getLogger(InternalApi.class);

    /** A room answers a reservation within a tick; this is only for a worker that hangs. */
    static final long RESERVATION_TIMEOUT_MS = 3000;
    static final int MAX_ACCOUNTS = 20;

    private final RoomManager rooms;
    private final ResultSpool spool;
    private final ObjectMapper json;
    private final ScheduledExecutorService timer;
    /** How far the I/O threads are behind, in ms (net.IoDelay). */
    private final DoubleSupplier ioDelayMs;
    private final int drainMinutes;

    public InternalApi(RoomManager rooms, ResultSpool spool, ObjectMapper json, ScheduledExecutorService timer, DoubleSupplier ioDelayMs,
            int drainMinutes) {
        this.rooms = rooms;
        this.spool = spool;
        this.json = json;
        this.timer = timer;
        this.ioDelayMs = ioDelayMs;
        this.drainMinutes = drainMinutes;
    }

    public CompletableFuture<ApiResponse> handle(String method, String path, byte[] body, String requestId) {
        try {
            switch (path) {
                case "/internal/reservations":
                    return "POST".equals(method) ? reserve(read(body, ReservationRequest.class), requestId) : notAllowed(requestId);
                case "/internal/status":
                    return "GET".equals(method) ? ok(status()) : notAllowed(requestId);
                case "/internal/switches":
                    return "PUT".equals(method) ? ok(switches(read(body, SwitchesRequest.class))) : notAllowed(requestId);
                case "/internal/sessions":
                    return "GET".equals(method) ? ok(sessions()) : notAllowed(requestId);
                case "/internal/kick":
                    return "POST".equals(method) ? ok(kick(read(body, KickRequest.class))) : notAllowed(requestId);
                case "/internal/drain":
                    return "POST".equals(method) ? ok(drain(body.length == 0 ? null : read(body, DrainRequest.class))) : notAllowed(requestId);
                case "/internal/health":
                    return "GET".equals(method) ? health() : notAllowed(requestId);
                default:
                    return error(404, "NOT_FOUND", "There's no " + path, requestId);
            }
        } catch (BadRequest e) {
            return error(400, e.code, e.getMessage(), requestId);
        } catch (RuntimeException e) {
            log.error("Internal API: {} {} failed (request {})", method, path, requestId, e);
            return error(500, "INTERNAL_ERROR", "Something went wrong; see the log of the game-server", requestId);
        }
    }

    // ---------------------------------------------------------------- endpoints

    private CompletableFuture<ApiResponse> reserve(ReservationRequest request, String requestId) {
        Mode mode = Mode.ofName(request.getMode());
        if (mode == null) {
            throw new BadRequest("mode: unknown mode " + request.getMode());
        }
        if (request.getLineup() != null) {
            Lineup lineup = lineup(mode, request, () -> rooms.rulesOf(mode)); // read only for DOMINATION
            return answer(rooms.reserve(mode, null, lineup.accounts(), null, lineup), requestId);
        }
        if (mode.isClosed() && request.getRoomId() == null) {
            throw new BadRequest("lineup: a new room of " + mode + " needs the lineup of its guild match");
        }
        List<Long> accounts = request.getAccountIds();
        if (accounts == null || accounts.isEmpty() || accounts.size() > MAX_ACCOUNTS) {
            throw new BadRequest("accountIds: 1 to " + MAX_ACCOUNTS + " accounts");
        }
        Set<Long> unique = new LinkedHashSet<>();
        for (Long id : accounts) {
            if (id == null || id <= 0) {
                throw new BadRequest("accountIds: every id must be above 0");
            }
            unique.add(id);
        }
        String roomId = request.getRoomId();
        if (roomId != null && (roomId.isEmpty() || roomId.length() > LifeResult.MAX_ROOM_ID)) {
            throw new BadRequest("roomId: 1 to " + LifeResult.MAX_ROOM_ID + " characters, or none for a new room");
        }
        Long withAccount = request.getWithAccount();
        if (withAccount != null && (withAccount <= 0 || roomId == null)) {
            throw new BadRequest("withAccount: an account id above 0, and only with a roomId");
        }
        return answer(rooms.reserve(mode, roomId, new ArrayList<>(unique), withAccount), requestId);
    }

    /**
     * A new guild match room (guild-battles.md §2, D174): one side per team of the mode (Guild Clash: 3 or 4 sides, D178), each of
     * another guild, every account on one side only, at most MAX_ACCOUNTS together. A side larger than the seats of a team is
     * ROOM_FULL (409).
     */
    private static Lineup lineup(Mode mode, ReservationRequest request, Supplier<ModeRules> rules) {
        LineupRequest l = request.getLineup();
        if (!mode.isClosed()) {
            throw new BadRequest("lineup: only for a guild mode (GUILD_WAR, GUILD_CLASH)");
        }
        if (request.getRoomId() != null || request.getWithAccount() != null || request.getAccountIds() != null) {
            throw new BadRequest("lineup: it opens a new room, without roomId, withAccount and accountIds (the lineup has the accounts)");
        }
        if (l.getGuildMatchId() == null || l.getGuildMatchId() <= 0 || l.getFriendly() == null) {
            throw new BadRequest("lineup: guildMatchId above 0 and friendly are needed");
        }
        int fewest = mode.fewestSides();
        if (l.getSides() == null || l.getSides().size() < fewest || l.getSides().size() > mode.teams()) {
            throw new BadRequest("lineup.sides: one per team of " + mode + " (" + (fewest == mode.teams() ? "" : fewest + " to ")
                    + mode.teams() + ")");
        }
        Set<Integer> teams = new HashSet<>();
        Set<Long> guilds = new HashSet<>();
        Set<Long> accounts = new HashSet<>();
        List<Lineup.Side> sides = new ArrayList<>();
        for (SideRequest side : l.getSides()) {
            Integer team = side == null ? null : side.getTeam();
            if (team == null || team < 1 || team > mode.teams() || !teams.add(team)) {
                throw new BadRequest("lineup.sides: the teams 1 to " + mode.teams() + ", each once");
            }
            if (side.getGuildId() == null || side.getGuildId() <= 0 || !guilds.add(side.getGuildId())) {
                throw new BadRequest("lineup.sides: a guildId above 0, another guild on each side");
            }
            if (side.getAccountIds() == null || side.getAccountIds().isEmpty()) {
                throw new BadRequest("lineup.sides: at least one account on each side");
            }
            for (Long id : side.getAccountIds()) {
                if (id == null || id <= 0 || !accounts.add(id)) {
                    throw new BadRequest("lineup.sides: account ids above 0, each account on one side only, once");
                }
            }
            sides.add(new Lineup.Side(side.getTeam(), side.getGuildId(), new ArrayList<>(side.getAccountIds())));
        }
        if (accounts.size() > MAX_ACCOUNTS) {
            throw new BadRequest("lineup: at most " + MAX_ACCOUNTS + " accounts");
        }
        return new Lineup(l.getGuildMatchId(), l.getFriendly(), ruleSet(mode, l.getRuleSet(), rules), sides);
    }

    /** The rule set of a lineup (D183): the mode's own without one; DOMINATION needs the dominators in the file of the mode. */
    private static RuleSet ruleSet(Mode mode, String name, Supplier<ModeRules> rules) {
        if (name == null) {
            return RuleSet.defaultOf(mode);
        }
        RuleSet ruleSet = Arrays.stream(RuleSet.values()).filter(r -> r.name().equals(name) && r.fits(mode)).findFirst().orElse(null);
        if (ruleSet == null) {
            throw new BadRequest("lineup.ruleSet: " + (mode == Mode.GUILD_CLASH ? "CLASH" : "KILLS or DOMINATION") + " in " + mode);
        }
        if (ruleSet == RuleSet.DOMINATION && rules.get().getDomination() == null) {
            throw new BadRequest("lineup.ruleSet: DOMINATION needs the dominators in the game data file of " + mode);
        }
        return ruleSet;
    }

    /**
     * The reservation's answer, or ROOM_BUSY after 3 s. A guild match room may still open after that: nobody comes, it ends VOID and
     * closes by itself; the lobby's retry opens another room for the same guild match, as it gets no tickets for the first one.
     */
    private CompletableFuture<ApiResponse> answer(CompletableFuture<Reservation> answer, String requestId) {
        timer.schedule(() -> answer.complete(null), RESERVATION_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        return answer.thenApply(r -> {
            if (r == null) {
                return response(503, error("ROOM_BUSY", "The room didn't answer in time", requestId));
            }
            if (!r.isHeld()) {
                return response(409, error(r.getProblem().name(), problemText(r.getProblem()), requestId));
            }
            return response(200, new ReservationAnswer(r.getRoomId(), r.getExpiresAt(), r.getTeam() == 0 ? null : r.getTeam()));
        });
    }

    private static String problemText(Reservation.Problem problem) {
        switch (problem) {
            case ROOM_FULL:
                return "The room has no free seat for all of the accounts";
            case ROOM_GONE:
                return "The room is closed";
            case NODE_DRAINING:
                return "This game-server takes no new players";
            case ROOM_LIMIT:
                return "This game-server has its maximum of rooms";
            case FRIEND_GONE:
                return "The friend has no tank in this room any more";
            case NOT_LISTED:
                return "An account isn't on the lineup of this guild match";
            default:
                return "The mode is switched off on this game-server";
        }
    }

    NodeStatus status() {
        List<RoomStatus> list = rooms.roomStatuses();
        List<RoomRow> rows = new ArrayList<>(list.size());
        int players = 0;
        int bots = 0;
        for (RoomStatus r : list) {
            rows.add(new RoomRow(r.getId(), r.getMode(), r.getHumans(), r.getBots(), r.getHeld(), r.getAvgLevel(), r.getTickP99Ms(),
                    r.getTeams().isEmpty() ? null : r.getTeams()));
            players += r.getHumans();
            bots += r.getBots();
        }
        List<String> playable = new ArrayList<>();
        for (Mode mode : rooms.playable()) {
            playable.add(mode.name());
        }
        return new NodeStatus(rooms.node(), rooms.state().name(), rooms.drainEndsAt(), rooms.gameDataVersion(), players, bots,
                rooms.maxRooms(), ioDelayMs.getAsDouble(), playable, rows, rooms.workerStatuses(), spool.status(), switchesView(rooms.switches()));
    }

    private SwitchesView switches(SwitchesRequest request) {
        if (request.getModes() == null || request.getBotsEnabled() == null || request.getBotsFillTo() == null) {
            throw new BadRequest("modes, botsEnabled and botsFillTo are needed");
        }
        Set<Mode> modes = EnumSet.noneOf(Mode.class);
        for (String name : request.getModes()) {
            Mode mode = Mode.ofName(name);
            if (mode == null) {
                throw new BadRequest("modes: unknown mode " + name);
            }
            modes.add(mode);
        }
        int fillTo = request.getBotsFillTo();
        if (fillTo < 0 || fillTo > GameSwitches.MAX_FILL_TO) {
            throw new BadRequest("botsFillTo: 0 to " + GameSwitches.MAX_FILL_TO);
        }
        GameSwitches switches = new GameSwitches(modes, request.getBotsEnabled(), fillTo);
        rooms.setSwitches(switches);
        return switchesView(switches);
    }

    private SessionsView sessions() {
        List<SessionRow> rows = new ArrayList<>();
        for (RoomStatus r : rooms.roomStatuses()) {
            for (RoomStatus.Session s : r.getSessions()) {
                rows.add(new SessionRow(s.getAccountId(), r.getId(), r.getMode(), s.isConnected()));
            }
        }
        return new SessionsView(rows);
    }

    private KickAnswer kick(KickRequest request) {
        if (request.getAccountId() == null || request.getAccountId() <= 0) {
            throw new BadRequest("accountId must be above 0");
        }
        Codes.Kick reason;
        if (request.getReason() == null || "ADMIN".equals(request.getReason())) {
            reason = Codes.Kick.ADMIN;
        } else if ("BANNED".equals(request.getReason())) {
            reason = Codes.Kick.BANNED;
        } else if ("DUPLICATE".equals(request.getReason())) {
            reason = Codes.Kick.DUPLICATE;
        } else {
            throw new BadRequest("reason: ADMIN, BANNED or DUPLICATE");
        }
        boolean found = rooms.kick(request.getAccountId(), reason);
        if (found) {
            log.info("Internal API: account {} kicked ({})", request.getAccountId(), reason);
        }
        return new KickAnswer(found);
    }

    private DrainAnswer drain(DrainRequest request) {
        int minutes = request == null || request.getMinutes() == null ? drainMinutes : request.getMinutes();
        if (minutes < 0 || minutes > 24 * 60) {
            throw new BadRequest("minutes: 0 to 1440");
        }
        Instant end = rooms.drain(minutes);
        return new DrainAnswer(rooms.state().name(), end);
    }

    private CompletableFuture<ApiResponse> health() {
        boolean up = rooms.workersAlive();
        return CompletableFuture.completedFuture(response(up ? 200 : 503,
                new Health(up ? "UP" : "DOWN", rooms.state().name(), up ? null : "a room worker didn't run for 5 s")));
    }

    private static SwitchesView switchesView(GameSwitches s) {
        List<String> modes = new ArrayList<>();
        for (Mode mode : s.getModes()) {
            modes.add(mode.name());
        }
        return new SwitchesView(modes, s.isBotsEnabled(), s.getBotsFillTo());
    }

    // ---------------------------------------------------------------- JSON

    private <T> T read(byte[] body, Class<T> type) {
        if (body.length == 0) {
            throw new BadRequest("BAD_REQUEST", "The request needs a JSON body");
        }
        try {
            return json.readValue(body, type);
        } catch (IOException e) {
            throw new BadRequest("BAD_REQUEST", "The request body isn't valid JSON, or a field has the wrong type");
        }
    }

    private CompletableFuture<ApiResponse> ok(Object body) {
        return CompletableFuture.completedFuture(response(200, body));
    }

    private CompletableFuture<ApiResponse> notAllowed(String requestId) {
        return error(405, "METHOD_NOT_ALLOWED", "This method isn't allowed here", requestId);
    }

    private CompletableFuture<ApiResponse> error(int status, String code, String message, String requestId) {
        return CompletableFuture.completedFuture(response(status, error(code, message, requestId)));
    }

    public ApiResponse errorResponse(int status, String code, String message, String requestId) {
        return response(status, error(code, message, requestId));
    }

    private static ErrorBody error(String code, String message, String requestId) {
        return new ErrorBody(new ErrorBody.Error(code, message, requestId));
    }

    private ApiResponse response(int status, Object body) {
        try {
            return new ApiResponse(status, json.writeValueAsBytes(body));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("can't write the answer", e);
        }
    }

    private static final class BadRequest extends RuntimeException {
        private final String code;

        BadRequest(String message) {
            this("VALIDATION_FAILED", message);
        }

        BadRequest(String code, String message) {
            super(message, null, false, false);
            this.code = code;
        }
    }

    // ---------------------------------------------------------------- bodies

    @Value
    public static class ReservationRequest {
        String mode;
        /** None: a new room. */
        String roomId;
        List<Long> accountIds;
        /** Joining a friend: the friend's tank must be in the room (409 FRIEND_GONE). */
        Long withAccount;
        /** A new guild match room (D174), instead of roomId, accountIds and withAccount. */
        LineupRequest lineup;
    }

    @Value
    public static class LineupRequest {
        Long guildMatchId;
        /** A challenge: the match doesn't count, nobody wins anything (D165). */
        Boolean friendly;
        /** KILLS (the default) or DOMINATION in Guild War, CLASH (the default) in Guild Clash (D183). */
        String ruleSet;
        List<SideRequest> sides;
    }

    @Value
    public static class SideRequest {
        /** 1 Blue, 2 Red */
        Integer team;
        Long guildId;
        /** the starters; only they may enter the room, on this side */
        List<Long> accountIds;
    }

    @Value
    public static class ReservationAnswer {
        String roomId;
        Instant expiresAt;
        /** The team of the accounts (1 Blue, 2 Red, 3 Green, 4 Purple); null without teams. */
        Integer team;
    }

    @Value
    public static class SwitchesRequest {
        List<String> modes;
        Boolean botsEnabled;
        Integer botsFillTo;
    }

    @Value
    public static class SwitchesView {
        List<String> modes;
        boolean botsEnabled;
        int botsFillTo;
    }

    @Value
    public static class KickRequest {
        Long accountId;
        /** ADMIN (default) or BANNED. */
        String reason;
    }

    @Value
    public static class KickAnswer {
        /** False: the account has no tank on this node. */
        boolean found;
    }

    @Value
    public static class DrainRequest {
        /** Default tanio.game.drain-minutes; 0 ends every life at once. */
        Integer minutes;
    }

    @Value
    public static class DrainAnswer {
        String state;
        Instant endsAt;
    }

    @Value
    public static class NodeStatus {
        int node;
        String state;
        /** Only while draining. */
        Instant drainEndsAt;
        int gameDataVersion;
        int players;
        int bots;
        /** The most rooms this node opens (tanio.game.max-rooms): with all of them open, the lobby asks for no new room (D135). */
        int maxRooms;
        /** How long the last probe waited in the queue of the slowest I/O thread: its players get packets this much late (D135). */
        double ioDelayMs;
        /** The modes this node can run: a game data file and the code. The lobby places players only there. */
        List<String> playable;
        List<RoomRow> rooms;
        List<WorkerStatus> workers;
        ResultSpool.Status spool;
        /** The lobby sends its switches when these differ (D116). */
        SwitchesView switches;
    }

    @Value
    public static class RoomRow {
        String id;
        String mode;
        int humans;
        int bots;
        int held;
        int avgLevel;
        double tickP99Ms;
        /** Per team: humans, bots and held seats; null without teams. */
        List<RoomStatus.TeamCount> teams;
    }

    @Value
    public static class SessionsView {
        List<SessionRow> sessions;
    }

    @Value
    public static class SessionRow {
        long accountId;
        String roomId;
        String mode;
        /** False: the connection is lost and the tank waits. */
        boolean connected;
    }

    @Value
    public static class Health {
        String status;
        String state;
        String problem;
    }

    @Value
    public static class ErrorBody {
        Error error;

        @Value
        public static class Error {
            String code;
            String message;
            String requestId;
        }
    }
}
