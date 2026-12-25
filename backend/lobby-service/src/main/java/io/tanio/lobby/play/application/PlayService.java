package io.tanio.lobby.play.application;

import io.tanio.common.error.ApiException;
import io.tanio.game.data.BattleRules.EquipmentRules;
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
import io.tanio.lobby.game.application.RoomReserve;
import io.tanio.lobby.guild.application.GuildDirectory;
import io.tanio.lobby.guild.application.GuildMatches;
import io.tanio.lobby.social.application.FriendService;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.Value;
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
 *
 * <p>Two more ways in (lobby.md §10, D141): {@link #playParty} places a whole party in one room, all or nothing, and joining a
 * friend reserves a seat in the friend's room. A guild war (D175): {@link #playGuildMatch} opens a closed room for two squads, and
 * a /play of the closed mode brings a starter back into its open guild match. Every ticket into the room of a guild match with
 * EQUAL stats (D183), the first and every way back in, has no persistent bonuses, no equipment and every class open.
 */
@Slf4j
@Service
public class PlayService {

    static final int MAX_TRIES = 3;
    /** EQUAL stats (D183): no persistent bonuses. */
    private static final Stats NO_BONUS = Stats.of(new double[Stat.values().length]);

    private final GameNodes nodes;
    private final GameSwitchSettings switches;
    private final BattleProfiles profiles;
    private final PlayLimiter limiter;
    private final RecentHolds holds;
    private final GameData gameData;
    private final TicketCodec tickets;
    private final FriendService friends;
    private final GuildDirectory guilds;
    private final GuildMatches guildMatches;
    private final RoomReserve reserve;
    private final Clock clock;

    /** What {@link #playGuildMatch} asks of its caller: to save the guild match, and to mark its room open. */
    public interface GuildMatchStore {

        /** Saves the guild match after the checks; it may refuse with its own exception. */
        GuildMatches.Created store();

        /** Its room is open: false if the match ended meanwhile (an admin), and then nobody gets a ticket. */
        boolean opened(long guildMatchId, GameNode node, String roomId);

        /** A tournament game may take a room of the room reserve (D188); every other guild match leaves them free. */
        default boolean tournamentGame() {
            return false;
        }
    }

    /** The room reserve for tournament games now (D188): the rooms held, the free rooms of the Guild War nodes, held back or not. */
    @Value
    public static class ReserveState {
        int rooms;
        Instant until;
        int freeRooms;
        /** Other modes open no new room on the Guild War nodes now, and the guild queues pair nobody. */
        boolean holdingBack;

        /** The new rooms that others than tournament games may open on the Guild War nodes now: all without a reserve. */
        public int roomsForOthers() {
            return rooms == 0 ? Integer.MAX_VALUE : Math.max(0, freeRooms - rooms);
        }
    }

    /** The room of a new guild match, and the answer of each starter. */
    @Value
    public static class GuildRoom {
        long guildMatchId;
        GameNode node;
        String roomId;
        Map<Long, PlayAnswer> answers;
    }

    public PlayService(GameNodes nodes, GameSwitchSettings switches, BattleProfiles profiles, PlayLimiter limiter, RecentHolds holds,
            GameData gameData, TicketCodec tickets, FriendService friends, GuildDirectory guilds, GuildMatches guildMatches,
            RoomReserve reserve, Clock clock) {
        this.reserve = reserve;
        this.friends = friends;
        this.guilds = guilds;
        this.guildMatches = guildMatches;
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
        return play(accountId, modeName, gameDataVersion, null);
    }

    /** @param friendId joining a friend (lobby.md §10), else null */
    public PlayAnswer play(long accountId, String modeName, int gameDataVersion, Long friendId) {
        lock(accountId);
        try {
            if (friendId != null) {
                return joinFriend(accountId, modeName, gameDataVersion, friendId);
            }
            Mode closed = Mode.ofName(modeName);
            if (closed != null && closed.isClosed()) {
                return backToGuildMatch(accountId, closed, gameDataVersion);
            }
            return choose(accountId, modeName, gameDataVersion);
        } finally {
            limiter.finished(accountId);
        }
    }

    /**
     * party.play (lobby.md §10, D141, D148): every member in one room, or nobody. First every member's play lock (no /play of a member
     * runs at the same time) and the checks: the same game data version as the leader, no place, not banned, a battle profile. Then
     * the room choice for k seats below the soft cap, one reservation for all, and a ticket for each.
     *
     * @param members          the leader first
     * @param gameDataVersions the version of each member's socket; a member without a socket is missing
     * @param membersNow       the members of the party now: one who left or joined meanwhile makes the party not ready
     * @return member → its answer
     * @throws PartyNotReady   with the members that can't play now
     */
    public Map<Long, PlayAnswer> playParty(List<Long> members, String modeName, Map<Long, Integer> gameDataVersions,
            Supplier<List<Long>> membersNow) {
        long leader = members.get(0);
        Mode mode = mode(modeName);
        lock(leader);
        List<Long> locked = new ArrayList<>(Collections.singletonList(leader));
        try {
            List<Long> notReady = new ArrayList<>();
            for (Long member : members.subList(1, members.size())) {
                if (limiter.tryRun(member)) {
                    locked.add(member);
                } else {
                    notReady.add(member);
                }
            }
            Integer version = gameDataVersions.get(leader);
            for (Long member : members) {
                if (version == null || !version.equals(gameDataVersions.get(member)) || nodes.place(member).isPresent()
                        || nodes.isBlocked(member)) {
                    notReady.add(member);
                }
            }
            if (!notReady.isEmpty()) {
                throw new PartyNotReady(distinct(notReady));
            }
            targets(mode, version, 0, members.size(), false); // no seat anywhere: the answer comes without asking player-service
            List<BattleProfile> party = new ArrayList<>();
            for (Long member : members) {
                try {
                    party.add(profiles.get(member));
                } catch (ApiException e) {
                    if (!e.getCode().equals("AUTH_BANNED")) {
                        throw e;
                    }
                    notReady.add(member);
                }
            }
            if (!notReady.isEmpty()) {
                throw new PartyNotReady(notReady);
            }
            return placeParty(party, mode, version, () -> checkSameParty(members, membersNow.get()));
        } finally {
            for (Long account : locked) {
                limiter.finished(account);
            }
        }
    }

    /**
     * A guild match (guild-battles.md §4, D174, D175, D179), from the squad matcher on its own thread: one new closed room of the
     * mode (GUILD_WAR or GUILD_CLASH) for the starters of all sides. First the play lock of every starter and the checks of
     * {@link #playParty}: a socket with the game data version that most starters have, no place, not banned, a battle profile. Then
     * {@code store} saves the guild match and gives its lineup; then new rooms are tried, at most 3 reservations; the open room is
     * marked in the guild match; then a ticket for each starter. No starter gets a ticket unless all get one, and none before the
     * guild match knows its room.
     *
     * @param starters         the starters of all sides
     * @param gameDataVersions the version of each starter's socket; a starter without a socket is missing
     * @throws PartyNotReady   with the starters that can't play now; before {@code store} nothing is saved
     * @throws ApiException    PLAY_MODE_CLOSED, PLAY_NO_ROOM, PLAY_GAME_DATA_MISMATCH, PLAY_UNAVAILABLE, GUILD_MATCH_ENDED
     */
    public GuildRoom playGuildMatch(Mode mode, List<Long> starters, Map<Long, Integer> gameDataVersions, GuildMatchStore store) {
        if (!mode.isClosed()) {
            throw new IllegalArgumentException(mode + " isn't a guild mode");
        }
        List<Long> locked = new ArrayList<>();
        try {
            List<Long> notReady = new ArrayList<>();
            for (Long starter : starters) {
                if (limiter.tryRun(starter)) {
                    locked.add(starter);
                } else {
                    notReady.add(starter);
                }
            }
            Integer version = mostCommon(starters, gameDataVersions);
            for (Long starter : starters) {
                Integer own = gameDataVersions.get(starter);
                if (own == null || !own.equals(version) || nodes.place(starter).isPresent() || nodes.isBlocked(starter)) {
                    notReady.add(starter);
                }
            }
            if (!notReady.isEmpty()) {
                throw new PartyNotReady(distinct(notReady));
            }
            List<RoomChooser.Target> targets = new ArrayList<>();
            for (RoomChooser.Target target : targets(mode, version, 0, starters.size(), store.tournamentGame())) {
                if (target.getRoomId() == null) {
                    targets.add(target); // a guild match never shares a room
                }
            }
            if (targets.isEmpty()) {
                throw noRoom("No game-server can open a room at the moment");
            }
            List<BattleProfile> team = new ArrayList<>();
            List<Stats> bonuses = new ArrayList<>();
            for (Long starter : starters) {
                try {
                    BattleProfile profile = profiles.get(starter);
                    bonuses.add(checkedBonus(profile));
                    team.add(profile);
                } catch (ApiException e) {
                    if (!e.getCode().equals("AUTH_BANNED")) {
                        throw e;
                    }
                    notReady.add(starter);
                }
            }
            if (!notReady.isEmpty()) {
                throw new PartyNotReady(notReady);
            }
            GuildMatches.Created created = store.store();
            NodeApi.Lineup lineup = lineup(created);
            for (int i = 0; i < targets.size() && i < MAX_TRIES; i++) {
                GameNode node = targets.get(i).getNode();
                NodeApi.Reservation room = nodes.reserve(node, mode.name(), lineup);
                if (room.isHeld()) {
                    for (Long starter : starters) {
                        if (nodes.isBlocked(starter)) {
                            notReady.add(starter); // banned meanwhile: the room waits for nobody and ends its match itself
                        }
                    }
                    if (!notReady.isEmpty()) {
                        throw new PartyNotReady(notReady);
                    }
                    if (!store.opened(lineup.getGuildMatchId(), node, room.getRoomId())) {
                        throw new ApiException(HttpStatus.CONFLICT, "GUILD_MATCH_ENDED", "The guild match ended before it started");
                    }
                    Instant now = clock.instant();
                    Map<Long, PlayAnswer> answers = new LinkedHashMap<>();
                    for (int m = 0; m < team.size(); m++) {
                        holds.add(node.getId(), room.getRoomId(), now);
                        answers.put(starters.get(m), sign(team.get(m), bonuses.get(m), node, room.getRoomId(), mode,
                                created.isEqualStats()));
                    }
                    return new GuildRoom(lineup.getGuildMatchId(), node, room.getRoomId(), answers);
                }
                log.info("Play: guild match {} got no room on node {}: {}", lineup.getGuildMatchId(), node.getId(), room.getRefusal());
            }
            throw noRoom("No game-server can open a room at the moment");
        } finally {
            for (Long account : locked) {
                limiter.finished(account);
            }
        }
    }

    /** The lineup of the room (D174, D183): the sides in team order and the rule set. */
    private static NodeApi.Lineup lineup(GuildMatches.Created created) {
        List<NodeApi.Side> sides = new ArrayList<>();
        for (int i = 0; i < created.getSides().size(); i++) {
            GuildMatches.Side side = created.getSides().get(i);
            sides.add(new NodeApi.Side(i + 1, side.getGuildId(), side.getAccountIds()));
        }
        return new NodeApi.Lineup(created.getGuildMatchId(), created.isFriendly(), created.getRuleSet(), sides);
    }

    /** The game data version of most starters with a socket (of two as common, the newer); null if none has a socket. */
    private static Integer mostCommon(List<Long> starters, Map<Long, Integer> versions) {
        Map<Integer, Integer> counts = new LinkedHashMap<>();
        for (Long starter : starters) {
            Integer version = versions.get(starter);
            if (version != null) {
                counts.merge(version, 1, Integer::sum);
            }
        }
        Integer best = null;
        for (Map.Entry<Integer, Integer> e : counts.entrySet()) {
            if (best == null || e.getValue() > counts.get(best) || e.getValue().equals(counts.get(best)) && e.getKey() > best) {
                best = e.getKey();
            }
        }
        return best;
    }

    /**
     * Back into the guild match (D165(4), D175): a starter of an open guild match whose room is open gets a ticket for that room, also
     * when the mode was switched off or the node drains since then: its side is its seat. A place elsewhere is given up first. The
     * ticket has the stats of the match's policy (D183).
     */
    private PlayAnswer backToGuildMatch(long accountId, Mode mode, int gameDataVersion) {
        if (nodes.isBlocked(accountId)) {
            throw banned();
        }
        GuildMatches.Room match = guildMatches.roomOf(accountId).filter(r -> r.getMode() == mode).orElseThrow(() -> new ApiException(
                HttpStatus.CONFLICT, "PLAY_MODE_CLOSED", "The mode " + mode + " is played only in guild matches"));
        NodeView view = nodes.node(match.getNode()).filter(NodeView::isUp).orElseThrow(() -> noRoom("The game-server of your guild match"
                + " doesn't answer"));
        if (view.getStatus().getGameDataVersion() != gameDataVersion) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAY_GAME_DATA_MISMATCH", "The game-server of your guild match has game data"
                    + " version " + view.getStatus().getGameDataVersion() + ": update the game");
        }
        BattleProfile profile = profiles.get(accountId);
        Stats bonus = checkedBonus(profile);
        GameNode node = view.getNode();
        NodeApi.Reservation seat = nodes.reserve(node, mode.name(), match.getRoomId(), Collections.singletonList(accountId), null);
        if (!seat.isHeld()) {
            log.info("Play: account {} can't go back to guild match {} in room {} on node {}: {}", accountId, match.getGuildMatchId(),
                    match.getRoomId(), node.getId(), seat.getRefusal());
            if ("ROOM_GONE".equals(seat.getRefusal()) || "NOT_LISTED".equals(seat.getRefusal())) {
                throw new ApiException(HttpStatus.CONFLICT, "PLAY_GUILD_MATCH_OVER", "Your guild match is over");
            }
            throw unavailable(); // the node didn't answer in time: try again
        }
        Optional<Place> own = nodes.place(accountId);
        if (own.isPresent() && !own.get().isIn(node.getId(), match.getRoomId())) {
            Optional<NodeView> ownNode = nodes.node(own.get().getNode());
            if (ownNode.isPresent() && ownNode.get().isUp() && !nodes.kickOn(ownNode.get().getNode(), accountId, "DUPLICATE")) {
                throw unavailable(); // the old tank or ticket may still be used: no second one
            }
        }
        return ticket(profile, bonus, node, seat.getRoomId(), mode, match.isEqualStats());
    }

    /** @throws PartyNotReady with the members that left or joined */
    private static void checkSameParty(List<Long> before, List<Long> now) {
        List<Long> changed = new ArrayList<>();
        for (Long member : before) {
            if (!now.contains(member)) {
                changed.add(member);
            }
        }
        for (Long member : now) {
            if (!before.contains(member)) {
                changed.add(member);
            }
        }
        if (!changed.isEmpty()) {
            throw new PartyNotReady(changed);
        }
    }

    /**
     * One reservation for the whole party, then a ticket for each member. Right before the reservation and again before the first
     * ticket: the party is still the same, and nobody was banned meanwhile. So no member gets a ticket unless all get one.
     */
    private Map<Long, PlayAnswer> placeParty(List<BattleProfile> party, Mode mode, int gameDataVersion, Runnable checkSameParty) {
        List<Long> accounts = new ArrayList<>();
        List<Stats> bonuses = new ArrayList<>();
        int levels = 0;
        for (BattleProfile profile : party) {
            accounts.add(profile.getAccountId());
            bonuses.add(checkedBonus(profile));
            levels += profile.getLevel();
        }
        List<RoomChooser.Target> targets = targets(mode, gameDataVersion, levels / party.size(), party.size(), false);
        for (int i = 0; i < targets.size() && i < MAX_TRIES; i++) {
            RoomChooser.Target target = targets.get(i);
            checkSameParty.run();
            NodeApi.Reservation seats = nodes.reserve(target.getNode(), mode.name(), target.getRoomId(), accounts, null);
            if (seats.isHeld()) {
                checkSameParty.run(); // a refused party leaves its held seats to run out
                List<Long> banned = new ArrayList<>();
                for (Long account : accounts) {
                    if (nodes.isBlocked(account)) {
                        banned.add(account);
                    }
                }
                if (!banned.isEmpty()) {
                    throw new PartyNotReady(banned);
                }
                Instant now = clock.instant();
                Map<Long, PlayAnswer> answers = new LinkedHashMap<>();
                for (int m = 0; m < party.size(); m++) {
                    holds.add(target.getNode().getId(), seats.getRoomId(), now);
                    answers.put(accounts.get(m), sign(party.get(m), bonuses.get(m), target.getNode(), seats.getRoomId(), mode));
                }
                return answers;
            }
            log.info("Play: party {} got no seats in {} on node {}: {}", accounts,
                    target.getRoomId() == null ? "a new room" : "room " + target.getRoomId(), target.getNode().getId(), seats.getRefusal());
        }
        throw noRoom("No room has " + party.size() + " free seats at the moment");
    }

    /**
     * Joining a friend (lobby.md §10): a seat in the room where the friend has a tank of this mode now. The own place, if it is
     * elsewhere, is given up first. The friend's node may use all seats of the room for this.
     */
    private PlayAnswer joinFriend(long accountId, String modeName, int gameDataVersion, long friendId) {
        Mode mode = mode(modeName);
        if (nodes.isBlocked(accountId)) {
            throw banned();
        }
        if (!switches.isOpen(mode) || !gameData.modes().contains(mode)) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAY_MODE_CLOSED", "The mode " + mode + " is closed now");
        }
        Place friend = nodes.place(friendId).filter(p -> !p.isTicket() && p.getMode().equals(mode.name())).orElse(null);
        if (friend == null || !mayJoin(accountId, friendId)) {
            throw friendNotInGame();
        }
        NodeView view = nodes.node(friend.getNode()).filter(NodeView::isUp).orElseThrow(PlayService::friendRoomFull);
        if (view.getStatus().getGameDataVersion() != gameDataVersion) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAY_GAME_DATA_MISMATCH",
                    "The friend's game-server has game data version " + view.getStatus().getGameDataVersion() + ": update the game");
        }
        BattleProfile profile = profiles.get(accountId);
        Stats bonus = checkedBonus(profile);
        GameNode node = view.getNode();
        // the seat first: a player whose friend's room can't take it keeps its own tank
        NodeApi.Reservation seat = nodes.reserve(node, mode.name(), friend.getRoomId(), Collections.singletonList(accountId), friendId);
        if (!seat.isHeld()) {
            log.info("Play: account {} can't join friend {} in room {} on node {}: {}", accountId, friendId, friend.getRoomId(),
                    node.getId(), seat.getRefusal());
            throw "FRIEND_GONE".equals(seat.getRefusal()) ? friendNotInGame() : friendRoomFull();
        }
        holds.add(node.getId(), seat.getRoomId(), clock.instant());
        Optional<Place> own = nodes.place(accountId);
        if (own.isPresent() && !own.get().isIn(node.getId(), friend.getRoomId())) {
            Optional<NodeView> ownNode = nodes.node(own.get().getNode());
            if (ownNode.isPresent() && ownNode.get().isUp() && !nodes.kickOn(ownNode.get().getNode(), accountId, "DUPLICATE")) {
                throw unavailable(); // the old tank or ticket may still be used: no second one; the held seat runs out
            }
        }
        return ticket(profile, bonus, node, seat.getRoomId(), mode);
    }

    private void lock(long accountId) {
        if (!limiter.tryCall(accountId, clock.instant())) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "PLAY_TOO_OFTEN", "One /play every 2 seconds, and one at a time");
        }
    }

    /** The mode of a /play: a guild mode is played only in guild matches, in closed rooms (D174); a way back to one is still open. */
    private static Mode mode(String modeName) {
        Mode mode = Mode.ofName(modeName);
        if (mode == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "mode: there's no mode " + modeName);
        }
        if (mode.isClosed()) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAY_MODE_CLOSED", "The mode " + mode + " is played only in guild matches");
        }
        return mode;
    }

    private static List<Long> distinct(List<Long> accounts) {
        return new ArrayList<>(new LinkedHashSet<>(accounts));
    }

    private PlayAnswer choose(long accountId, String modeName, int gameDataVersion) {
        Mode mode = mode(modeName);
        if (nodes.isBlocked(accountId)) {
            throw banned();
        }
        if (!nodes.place(accountId).isPresent()) {
            targets(mode, gameDataVersion, 0, 1, false); // throws when there is no seat for anybody: the level only orders the rooms
        }
        BattleProfile profile = profiles.get(accountId);
        Stats bonus = checkedBonus(profile);

        PlayAnswer back = backToOwnRoom(profile, bonus, gameDataVersion);
        if (back != null) {
            return back;
        }
        List<RoomChooser.Target> targets = targets(mode, gameDataVersion, profile.getLevel(), 1, false);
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
     * The rooms to try for a new player, best first: rooms with a free seat, then new rooms on nodes that may open one; new rooms on
     * the Guild War nodes only while they have more free rooms than the room reserve, or for a tournament game (D188).
     *
     * @throws ApiException PLAY_MODE_CLOSED, PLAY_NO_ROOM (no node answers, or no seat anywhere), PLAY_GAME_DATA_MISMATCH
     */
    private List<RoomChooser.Target> targets(Mode mode, int gameDataVersion, int level, int seats, boolean tournamentGame) {
        if (!switches.isOpen(mode) || !gameData.modes().contains(mode)) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAY_MODE_CLOSED", "The mode " + mode + " is closed now");
        }
        ModeRules rules = gameData.mode(mode);
        RoomChooser.Choice choice = RoomChooser.choose(nodes.nodes(), mode.name(), Math.min(rules.getSoftCap(), rules.getSeats()),
                rules.hasTeams() ? rules.getTeams().getSoftCapPerTeam() : 0, seats, gameDataVersion, level, holds, clock.instant(),
                tournamentGame ? 0 : reserve.rooms(clock.instant()));
        if (choice.getProblem() == RoomChooser.Problem.NO_NODE) {
            throw noRoom("No game-server answers at the moment");
        }
        if (choice.getProblem() == RoomChooser.Problem.GAME_DATA_MISMATCH) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAY_GAME_DATA_MISMATCH",
                    "No game-server has game data version " + gameDataVersion + ": update the game, or try again in a few minutes");
        }
        if (choice.getTargets().isEmpty()) {
            throw noRoom(choice.isHeldBack() ? "The free rooms are kept for a tournament now" : "No room has a free seat at the moment");
        }
        return choice.getTargets();
    }

    /**
     * The room reserve now (D188), for the guild queues and the admin; it logs when holding back starts and ends. The free rooms are
     * those of the game data version that has the fewest (during a release the nodes have two).
     */
    public ReserveState reserveState() {
        Instant now = clock.instant();
        RoomReserve.Hold hold = reserve.current();
        int rooms = hold.getUntil().isAfter(now) ? hold.getRooms() : 0;
        int free = RoomChooser.freeGuildRooms(nodes.nodes(), holds, now, null);
        boolean holding = rooms > 0 && free <= rooms;
        reserve.holding(holding, free, now);
        return new ReserveState(rooms, rooms > 0 ? hold.getUntil() : null, free, holding);
    }

    /**
     * One tank per account (D115, D132): a tank or a fresh ticket → the same room; the node needs no free seat for it. If that room
     * can't take the player (other game data, a refusal), the old place is kicked first: its tank ends, its tickets are void, and
     * only then may the player get a room elsewhere. A guild match room: the ticket has the stats of the match's policy (D183); if
     * the lobby has ended that match, the place is kicked.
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
        Optional<GuildMatches.Room> guildMatch = mode != null && mode.isClosed()
                ? guildMatches.roomOf(accountId).filter(r -> r.isIn(node.getId(), place.getRoomId())) : Optional.empty();
        String why;
        if (mode == null) {
            why = "this lobby doesn't know the mode " + place.getMode();
        } else if (view.get().getStatus().getGameDataVersion() != gameDataVersion) {
            why = "the client has game data " + gameDataVersion;
        } else if (mode.isClosed() && !guildMatch.isPresent()) {
            why = "the lobby has ended its guild match";
        } else {
            NodeApi.Reservation seat = nodes.reserve(node, mode.name(), place.getRoomId(), accountId);
            if (seat.isHeld()) {
                return ticket(profile, bonus, node, seat.getRoomId(), mode, guildMatch.map(GuildMatches.Room::isEqualStats).orElse(false));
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
        return ticket(profile, bonus, node, roomId, mode, false);
    }

    private PlayAnswer ticket(BattleProfile profile, Stats bonus, GameNode node, String roomId, Mode mode, boolean equalStats) {
        if (nodes.isBlocked(profile.getAccountId())) {
            throw banned(); // the ban came during this call
        }
        return sign(profile, bonus, node, roomId, mode, equalStats);
    }

    /** A friend, or a member of the same guild without a block between us (lobby.md §10, step 3e). */
    private boolean mayJoin(long accountId, long otherId) {
        return friends.areFriends(accountId, otherId) || guilds.sameGuild(accountId, otherId) && !friends.blockedEitherWay(accountId, otherId);
    }

    private PlayAnswer sign(BattleProfile profile, Stats bonus, GameNode node, String roomId, Mode mode) {
        return sign(profile, bonus, node, roomId, mode, false);
    }

    /**
     * The ticket, without the check for a ban: the caller made it.
     *
     * @param equalStats a guild match with EQUAL stats (D183): no persistent bonuses, every class open, no equipment
     */
    private PlayAnswer sign(BattleProfile profile, Stats bonus, GameNode node, String roomId, Mode mode, boolean equalStats) {
        Instant issued = nodes.ticketTime(profile.getAccountId()); // whole seconds, after the second of a kick (D132)
        BattleProfile.Look look = profile.getLook();
        GuildDirectory.Membership guild = guilds.of(profile.getAccountId());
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
                .bonusPct(equalStats ? NO_BONUS : bonus)
                .classMask(equalStats ? allClasses() : classMask(profile.getClasses()))
                .look(new JoinTicket.Look(text(look == null ? null : look.getAvatar()), text(look == null ? null : look.getCannonShape()),
                        text(look == null ? null : look.getSkin())))
                .items(equalStats ? new LinkedHashMap<>() : items(profile.getEquipment()))
                .guildId(guild == null ? null : guild.getGuildId())
                .guildTag(guild == null ? null : guild.getTag())
                .guildRole(guild == null ? null : guild.getRole().name())
                .build();
        String signed = tickets.sign(ticket);
        nodes.ticketSigned(profile.getAccountId(), node, roomId, mode.name());
        log.info("Play: account {} → room {} on node {} ({}{})", profile.getAccountId(), roomId, node.getId(), mode,
                equalStats ? ", equal stats" : "");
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

    /** Every class of the game data with a protocol id below 32: EQUAL stats (D183). */
    private long allClasses() {
        long mask = 0;
        for (TankClass c : gameData.getClasses().all()) {
            if (c.getIndex() < 32) {
                mask |= 1L << c.getIndex();
            }
        }
        return mask;
    }

    /**
     * The equipment for the visit (economy-and-shop.md §4.1): owned, at most the per-match limit of the game data. A code this lobby
     * doesn't know (newer game data) is left out; the game-server checks again.
     */
    private Map<String, Integer> items(Map<String, Integer> owned) {
        Map<String, Integer> items = new LinkedHashMap<>();
        if (owned != null) {
            EquipmentRules rules = gameData.getBattle().getEquipment();
            for (Map.Entry<String, Integer> entry : owned.entrySet()) {
                EquipmentRules.Item item = rules.byCode(entry.getKey());
                int count = entry.getValue() == null ? 0 : Math.min(entry.getValue(), item == null ? 0 : item.getPerMatch());
                if (count > 0) {
                    items.put(entry.getKey(), count);
                }
            }
        }
        return items;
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

    /** Also for a block in either direction (they aren't friends then): one answer, so the block stays unknown. */
    private static ApiException friendNotInGame() {
        return new ApiException(HttpStatus.CONFLICT, "PLAY_FRIEND_NOT_IN_GAME", "Your friend plays no game of this mode now");
    }

    private static ApiException friendRoomFull() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PLAY_FRIEND_ROOM_FULL",
                "Your friend's room has no free seat now. Try again in a few seconds");
    }

    private static ApiException noRoom(String message) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PLAY_NO_ROOM", message + ". Try again in a few seconds");
    }
}
