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
 * POST /api/v1/play (lobby.md §4.1, D131): a seat in a room and a signed ticket for it.
 *
 * <ol>
 * <li>at most one call per account in 2 s; the mode exists</li>
 * <li>the battle profile from player-service: a banned account holds no seat, and its level is needed for the room choice</li>
 * <li>the account has a tank, or a ticket of the last 40 s → the same room, if its node is up and has the client's game data;
 *     also when the mode was closed since then</li>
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
        Instant now = clock.instant();
        if (!limiter.tryCall(accountId, now)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "PLAY_TOO_OFTEN", "One /play every 2 seconds");
        }
        Mode mode = Mode.ofName(modeName);
        if (mode == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "mode: there's no mode " + modeName);
        }
        BattleProfile profile = profiles.get(accountId);

        PlayAnswer back = backToOwnRoom(profile, gameDataVersion);
        if (back != null) {
            return back;
        }
        if (!switches.isOpen(mode) || !gameData.modes().contains(mode)) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAY_MODE_CLOSED", "The mode " + mode + " is closed now");
        }

        ModeRules rules = gameData.mode(mode);
        RoomChooser.Choice choice = RoomChooser.choose(nodes.nodes(), mode.name(), Math.min(rules.getSoftCap(), rules.getSeats()),
                gameDataVersion, profile.getLevel(), holds, now);
        if (choice.getProblem() == RoomChooser.Problem.NO_NODE) {
            throw noRoom("No game-server answers at the moment");
        }
        if (choice.getProblem() == RoomChooser.Problem.GAME_DATA_MISMATCH) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAY_GAME_DATA_MISMATCH",
                    "No game-server has game data version " + gameDataVersion + ": update the game, or try again in a few minutes");
        }
        List<RoomChooser.Target> targets = choice.getTargets();
        for (int i = 0; i < targets.size() && i < MAX_TRIES; i++) {
            RoomChooser.Target target = targets.get(i);
            NodeApi.Reservation seat = nodes.reserve(target.getNode(), mode.name(), target.getRoomId(), accountId);
            if (seat.isHeld()) {
                holds.add(target.getNode().getId(), seat.getRoomId(), now);
                return ticket(profile, target.getNode(), seat.getRoomId(), mode);
            }
            log.info("Play: account {} got no seat in {} on node {}: {}", accountId,
                    target.getRoomId() == null ? "a new room" : "room " + target.getRoomId(), target.getNode().getId(), seat.getRefusal());
        }
        throw noRoom("No room has a free seat at the moment");
    }

    /** One tank per account (D115): a tank or a fresh ticket → the same room; the node needs no free seat for it. */
    private PlayAnswer backToOwnRoom(BattleProfile profile, int gameDataVersion) {
        long accountId = profile.getAccountId();
        Optional<Place> found = nodes.place(accountId);
        if (!found.isPresent()) {
            return null;
        }
        Place place = found.get();
        Mode mode = Mode.ofName(place.getMode());
        Optional<NodeView> view = nodes.node(place.getNode());
        if (mode == null || !view.isPresent() || !view.get().isUp() || view.get().getStatus().getGameDataVersion() != gameDataVersion) {
            return null; // the old tank waits 30 s and ends; the player gets a new room
        }
        GameNode node = view.get().getNode();
        NodeApi.Reservation seat = nodes.reserve(node, mode.name(), place.getRoomId(), accountId);
        if (!seat.isHeld()) {
            log.info("Play: account {} can't go back to room {} on node {}: {}", accountId, place.getRoomId(), node.getId(),
                    seat.getRefusal());
            return null;
        }
        return ticket(profile, node, seat.getRoomId(), mode);
    }

    private PlayAnswer ticket(BattleProfile profile, GameNode node, String roomId, Mode mode) {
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
                .bonusPct(bonus(profile))
                .classMask(classMask(profile.getClasses()))
                .look(new JoinTicket.Look(text(look == null ? null : look.getAvatar()), text(look == null ? null : look.getCannonShape()),
                        text(look == null ? null : look.getSkin())))
                .build();
        String signed = tickets.sign(ticket);
        nodes.ticketSigned(profile.getAccountId(), node, roomId, mode.name());
        log.info("Play: account {} → room {} on node {} ({})", profile.getAccountId(), roomId, node.getId(), mode);
        return new PlayAnswer(mode.name(), node.wsPath(), signed, ticket.getExpiresAt());
    }

    private static Stats bonus(BattleProfile profile) {
        List<Double> list = profile.getBonusPct();
        if (list == null || list.size() != Stat.values().length) {
            throw new IllegalStateException("player-service sent " + (list == null ? "no" : list.size()) + " bonus values for account "
                    + profile.getAccountId() + ", not " + Stat.values().length);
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

    private static ApiException noRoom(String message) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PLAY_NO_ROOM", message + ". Try again in a few seconds");
    }
}
