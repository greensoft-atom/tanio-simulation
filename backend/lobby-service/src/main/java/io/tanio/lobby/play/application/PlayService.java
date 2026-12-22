package io.tanio.lobby.play.application;

import io.tanio.common.error.ApiException;
import io.tanio.game.data.GameData;
import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.data.Stat;
import io.tanio.game.data.Stats;
import io.tanio.game.data.TankClass;
import io.tanio.game.ticket.JoinTicket;
import io.tanio.game.ticket.TicketCodec;
import io.tanio.lobby.game.application.GameNode;
import io.tanio.lobby.game.application.GameNodes;
import io.tanio.lobby.game.application.GameSwitchSettings;
import io.tanio.lobby.game.application.NodeApi;
import io.tanio.lobby.game.application.NodeView;
import io.tanio.lobby.game.application.Place;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * POST /api/v1/play (lobby.md §4.1, D131, D132): a seat in a room and a signed ticket for it.
 *
 * <ol>
 * <li>at most one call per account in 2 s, and one at a time; the mode exists; the account isn't banned (as the lobby heard)</li>
 * <li>an account without a place: the mode is open and some room or node has a seat, else the answer comes without asking
 *     player-service. When every room is full, each waiting phone asks again every few seconds (load-test.md §5, D135)</li>
 * <li>the battle profile from player-service: a banned account holds no seat, and its level is needed for the room choice</li>
 * <li>the account has a tank, or a ticket of the last 40 s → the same room, if its node is up and has the client's game data;
 *     also when the mode was closed or the node drains since then. If that room can't take it, the old place is kicked first</li>
 * <li>otherwise the mode must be open, and the rooms of {@link RoomChooser} are tried, at most 3 reservations</li>
 * <li>the ticket, remembered in the directory until the node lists the account</li>
 * </ol>
 */
@Slf4j
@Service
public class PlayService {

    static final int MAX_TRIES = 3;

    private final GameNodes nodes;
    private final GameSwitchSettings switches;
    private final BattleProfiles profiles;
    private final PlayLimiter limiter;
    private final RecentHolds holds;
    private final GameData gameData;
    private final TicketCodec tickets;
    private final Clock clock;

    public PlayService(GameNodes nodes, GameSwitchSettings switches, BattleProfiles profiles, PlayLimiter limiter, RecentHolds holds,
            GameData gameData, TicketCodec tickets, Clock clock) {
        this.nodes = nodes;
        this.switches = switches;
        this.profiles = profiles;
        this.limiter = limiter;
        this.holds = holds;
        this.gameData = gameData;
        this.tickets = tickets;
        this.clock = clock;
    }

    public PlayAnswer play(long accountId, String modeName, int gameDataVersion) {
        if (!limiter.tryCall(accountId, clock.instant())) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "PLAY_TOO_OFTEN", "One /play every 2 seconds, and one at a time");
        }
        try {
            return choose(accountId, modeName, gameDataVersion);
        } finally {
            limiter.finished(accountId);
        }
    }

    private PlayAnswer choose(long accountId, String modeName, int gameDataVersion) {
        Mode mode = Mode.ofName(modeName);
        if (mode == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "mode: there's no mode " + modeName);
        }
        if (nodes.isBlocked(accountId)) {
            throw banned();
        }
        if (!nodes.place(accountId).isPresent()) {
            targets(mode, gameDataVersion, 0); // throws when there is no seat for anybody: the level only orders the rooms
        }
        BattleProfile profile = profiles.get(accountId);
        Stats bonus = checkedBonus(profile);

        PlayAnswer back = backToOwnRoom(profile, bonus, gameDataVersion);
        if (back != null) {
            return back;
        }
        List<RoomChooser.Target> targets = targets(mode, gameDataVersion, profile.getLevel());
        for (int i = 0; i < targets.size() && i < MAX_TRIES; i++) {
            RoomChooser.Target target = targets.get(i);
            NodeApi.Reservation seat = nodes.reserve(target.getNode(), mode.name(), target.getRoomId(), accountId);
            if (seat.isHeld()) {
                holds.add(target.getNode().getId(), seat.getRoomId(), clock.instant());
                return ticket(profile, bonus, target.getNode(), seat.getRoomId(), mode);
            }
            log.info("Play: account {} got no seat in {} on node {}: {}", accountId,
                    target.getRoomId() == null ? "a new room" : "room " + target.getRoomId(), target.getNode().getId(), seat.getRefusal());
        }
        throw noRoom("No room has a free seat at the moment");
    }

    /**
     * The rooms to try for a new player, best first: rooms with a free seat, then new rooms on nodes that may open one.
     *
     * @throws ApiException PLAY_MODE_CLOSED, PLAY_NO_ROOM (no node answers, or no seat anywhere), PLAY_GAME_DATA_MISMATCH
     */
    private List<RoomChooser.Target> targets(Mode mode, int gameDataVersion, int level) {
        if (!switches.isOpen(mode) || !gameData.modes().contains(mode)) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAY_MODE_CLOSED", "The mode " + mode + " is closed now");
        }
        ModeRules rules = gameData.mode(mode);
        RoomChooser.Choice choice = RoomChooser.choose(nodes.nodes(), mode.name(), Math.min(rules.getSoftCap(), rules.getSeats()),
                gameDataVersion, level, holds, clock.instant());
        if (choice.getProblem() == RoomChooser.Problem.NO_NODE) {
            throw noRoom("No game-server answers at the moment");
        }
        if (choice.getProblem() == RoomChooser.Problem.GAME_DATA_MISMATCH) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAY_GAME_DATA_MISMATCH",
                    "No game-server has game data version " + gameDataVersion + ": update the game, or try again in a few minutes");
        }
        if (choice.getTargets().isEmpty()) {
            throw noRoom("No room has a free seat at the moment");
        }
        return choice.getTargets();
    }

    /**
     * One tank per account (D115, D132): a tank or a fresh ticket → the same room; the node needs no free seat for it. If that room
     * can't take the player (other game data, a refusal), the old place is kicked first: its tank ends, its tickets are void, and
     * only then may the player get a room elsewhere.
     *
     * @return null when the account had no place, or its old place is cleared now
     */
    private PlayAnswer backToOwnRoom(BattleProfile profile, Stats bonus, int gameDataVersion) {
        long accountId = profile.getAccountId();
        Optional<Place> found = nodes.place(accountId);
        if (!found.isPresent()) {
            return null;
        }
        Place place = found.get();
        Optional<NodeView> view = nodes.node(place.getNode());
        if (!view.isPresent() || !view.get().isUp()) {
            return null; // nobody plays on a node that is down; if it comes back, its poll kicks the second tank
        }
        GameNode node = view.get().getNode();
        Mode mode = Mode.ofName(place.getMode());
        String why;
        if (mode == null) {
            why = "this lobby doesn't know the mode " + place.getMode();
        } else if (view.get().getStatus().getGameDataVersion() != gameDataVersion) {
            why = "the client has game data " + gameDataVersion;
        } else {
            NodeApi.Reservation seat = nodes.reserve(node, mode.name(), place.getRoomId(), accountId);
            if (seat.isHeld()) {
                return ticket(profile, bonus, node, seat.getRoomId(), mode);
            }
            why = seat.getRefusal();
        }
        log.info("Play: account {} can't go back to room {} on node {} ({}); that place is kicked", accountId, place.getRoomId(),
                node.getId(), why);
        if (!nodes.kickOn(node, accountId, "DUPLICATE")) {
            throw unavailable(); // the old tank or ticket may still be used: no second one
        }
        return null;
    }

    private PlayAnswer ticket(BattleProfile profile, Stats bonus, GameNode node, String roomId, Mode mode) {
        if (nodes.isBlocked(profile.getAccountId())) {
            throw banned(); // the ban came during this call
        }
        Instant issued = clock.instant().truncatedTo(ChronoUnit.SECONDS); // a JWT keeps whole seconds
        BattleProfile.Look look = profile.getLook();
        JoinTicket ticket = JoinTicket.builder()
                .id(UUID.randomUUID().toString())
                .accountId(profile.getAccountId())
                .issuedAt(issued)
                .expiresAt(issued.plus(JoinTicket.LIFETIME))
                .node(node.getId())
                .roomId(roomId)
                .mode(mode)
                .nickname(profile.getNickname())
                .tag(profile.getTag())
                .level(profile.getLevel())
                .vipLevel(profile.getVipLevel())
                .stars(profile.getStars())
                .bonusPct(bonus)
                .classMask(classMask(profile.getClasses()))
                .look(new JoinTicket.Look(text(look == null ? null : look.getAvatar()), text(look == null ? null : look.getCannonShape()),
                        text(look == null ? null : look.getSkin())))
                .build();
        String signed = tickets.sign(ticket);
        nodes.ticketSigned(profile.getAccountId(), node, roomId, mode.name());
        log.info("Play: account {} → room {} on node {} ({})", profile.getAccountId(), roomId, node.getId(), mode);
        return new PlayAnswer(mode.name(), node.wsPath(), signed, ticket.getExpiresAt());
    }

    /** A profile without a nickname or with a wrong bonus list is a bug of player-service: no ticket with it. */
    private static Stats checkedBonus(BattleProfile profile) {
        List<Double> list = profile.getBonusPct();
        if (profile.getNickname() == null || list == null || list.size() != Stat.values().length) {
            log.error("Play: player-service sent a bad battle profile for account {}: nickname {}, {} bonus values, not {}",
                    profile.getAccountId(), profile.getNickname(), list == null ? "no" : list.size(), Stat.values().length);
            throw unavailable();
        }
        double[] values = new double[list.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = list.get(i) == null ? 0 : list.get(i);
        }
        return Stats.of(values);
    }

    /** Bit n = the class with protocol id n. A class this lobby doesn't know (newer game data) is left out. */
    private long classMask(List<String> classes) {
        long mask = 0;
        if (classes != null) {
            for (String id : classes) {
                Optional<TankClass> found = gameData.getClasses().find(id);
                if (found.isPresent() && found.get().getIndex() < 32) {
                    mask |= 1L << found.get().getIndex();
                }
            }
        }
        return mask;
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static ApiException banned() {
        return new ApiException(HttpStatus.FORBIDDEN, "AUTH_BANNED", "This account is banned");
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PLAY_UNAVAILABLE", "The game can't be started now. Try again in a few seconds");
    }

    private static ApiException noRoom(String message) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PLAY_NO_ROOM", message + ". Try again in a few seconds");
    }
}
