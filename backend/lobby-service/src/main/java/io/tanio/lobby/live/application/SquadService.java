package io.tanio.lobby.live.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.error.ApiException;
import io.tanio.game.data.Mode;
import io.tanio.lobby.game.application.GameNode;
import io.tanio.lobby.game.application.GameSwitchSettings;
import io.tanio.lobby.game.application.NodeApi;
import io.tanio.lobby.guild.application.ChallengeInfo;
import io.tanio.lobby.guild.application.GuildChallenges;
import io.tanio.lobby.guild.application.GuildDirectory;
import io.tanio.lobby.guild.application.GuildMatches;
import io.tanio.lobby.guild.application.GuildNews;
import io.tanio.lobby.guild.application.GuildSettings;
import io.tanio.lobby.guild.application.GuildWarNotReady;
import io.tanio.lobby.guild.application.GuildWarSettings;
import io.tanio.lobby.play.application.PartyNotReady;
import io.tanio.lobby.play.application.PlayAnswer;
import io.tanio.lobby.play.application.PlayService;
import io.tanio.lobby.social.application.CardInfo;
import io.tanio.lobby.social.application.CardService;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * The squad messages of the lobby socket (guild-battles.md §4, lobby.md §11, D175, D179): open, join, leave, kick, ready, close,
 * queue (Guild War or Guild Clash), unqueue and accept. The squads are in {@link SquadBook}; here are the checks that need the guild,
 * the settings and the sockets, the pushes, and the start of a guild match for its squads: on a thread of its own, so the timer of
 * the sockets never waits for the calls of a start (MySQL, a game-server). The timer still reads the guild directory and the cards,
 * like it does for the parties.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SquadService {

    /** The modes with a queue of squads (D179). */
    private static final Set<Mode> QUEUES = Collections.unmodifiableSet(EnumSet.of(Mode.GUILD_WAR, Mode.GUILD_CLASH));

    private final SquadBook book;
    private final Sockets sockets;
    private final CardService cards;
    private final GuildDirectory directory;
    private final GuildSettings guildSettings;
    private final GuildWarSettings settings;
    private final GuildMatches matches;
    private final GuildChallenges challenges;
    private final GameSwitchSettings switches;
    private final PlayService play;
    private final Clock clock;
    private ExecutorService starter;

    @PostConstruct
    void start() {
        starter = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "guild-war-start");
            thread.setDaemon(true);
            return thread;
        });
    }

    @PreDestroy
    void stop() throws InterruptedException {
        starter.shutdown();
        starter.awaitTermination(5, TimeUnit.SECONDS);
    }

    /** One message of type squad.*; errors go back as error frames. */
    void handle(LiveSocket socket, Long rid, String type, JsonNode data) {
        long me = socket.getAccountId();
        try {
            switch (type) {
                case "squad.open":
                    push(open(me, data.path("size").asInt(0)));
                    break;
                case "squad.join":
                    push(book.join(player(me).getGuildId(), me));
                    break;
                case "squad.leave":
                    push(book.leave(me));
                    break;
                case "squad.kick":
                    push(book.kick(me, PartyService.id(data, "accountId")));
                    break;
                case "squad.ready":
                    JsonNode ready = data.path("ready");
                    if (!ready.isBoolean()) {
                        throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "ready: true or false");
                    }
                    push(book.ready(me, ready.asBoolean()));
                    break;
                case "squad.close":
                    push(book.close(me));
                    break;
                case "squad.queue":
                    push(queue(me, queueMode(data)));
                    break;
                case "squad.unqueue":
                    push(book.unqueue(me));
                    break;
                case "squad.accept":
                    long challengeId = PartyService.id(data, "challengeId");
                    SquadBook.Group group = accept(me, challengeId);
                    sockets.ok(socket, rid, null); // first: the squads are STARTING then
                    submit(group, challengeId);
                    return;
                default:
                    throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Unknown message type " + type);
            }
            sockets.ok(socket, rid, null);
        } catch (ApiException e) {
            sockets.error(socket, rid, e.getCode(), e.getMessage());
        }
    }

    /** The guild match of a squad ended (its result, the timeout, an admin; after the commit): the squads form again. */
    @TransactionalEventListener
    public void matchEnded(GuildNews.MatchEnded news) {
        push(book.matchEnded(news.getGuildMatchId()));
    }

    /** For hello: the squad of the account's guild, if it has one. */
    SquadInfo of(long accountId) {
        GuildDirectory.Membership guild = directory.of(accountId);
        SquadBook.Snapshot squad = guild == null ? null : book.ofGuild(guild.getGuildId());
        return squad == null ? null : info(squad);
    }

    /** For admins: every squad with the cards of its members. */
    public List<SquadInfo> list() {
        List<SquadInfo> result = new ArrayList<>();
        for (SquadBook.Snapshot squad : book.all()) {
            result.add(info(squad));
        }
        return result;
    }

    public boolean exists(long squadId) {
        return book.exists(squadId);
    }

    /** For admins: every member gets squad.gone with BROKEN. @return false if there is no such squad */
    public boolean breakUp(long squadId) {
        SquadBook.Outcome outcome = book.breakUp(squadId);
        if (outcome == null) {
            return false;
        }
        push(outcome);
        return true;
    }

    void socketOpened(long accountId) {
        book.socketOpened(accountId);
    }

    void socketClosed(long accountId, Instant now) {
        book.socketClosed(accountId, now);
    }

    /** Every second: the leavers, the end of the queue hours, and the groups of the queues, whose start goes to the start thread. */
    void tick(Instant now) {
        Set<Mode> open = EnumSet.noneOf(Mode.class);
        if (settings.isQueueOpen(now)) {
            for (Mode mode : QUEUES) {
                if (switches.isOpen(mode)) {
                    open.add(mode);
                }
            }
        }
        SquadBook.Tick tick = book.tick(now, sockets::isOnline, account -> {
            GuildDirectory.Membership m = directory.of(account);
            return m == null ? 0 : m.getGuildId();
        }, open);
        push(tick.getOutcome());
        for (SquadBook.Group group : tick.getGroups()) {
            submit(group, null);
        }
    }

    /** By a leader or vice who may play guild wars: a squad of 5 (the queues or a challenge) or 10 (a challenge). */
    private SquadBook.Outcome open(long me, int size) {
        if (size != GuildWarSettings.RANKED_SIZE && size != GuildWarSettings.MAX_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "size: " + GuildWarSettings.RANKED_SIZE + " or "
                    + GuildWarSettings.MAX_SIZE);
        }
        GuildDirectory.Membership guild = player(me);
        if (!guild.getRole().leads()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "GUILD_NOT_ALLOWED", "Only the leader and the vices open a squad");
        }
        return book.open(guild.getGuildId(), me, size, clock.instant());
    }

    /** squad.queue {mode}: GUILD_WAR (the ranked queue, also without a mode) or GUILD_CLASH. */
    private static Mode queueMode(JsonNode data) {
        JsonNode mode = data.path("mode");
        Mode queue = mode.isMissingNode() || mode.isNull() ? Mode.GUILD_WAR : Mode.ofName(mode.asText());
        if (queue == null || !QUEUES.contains(queue)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "mode: one of " + QUEUES);
        }
        return queue;
    }

    /** The queue of the mode: squads of 5, while the mode is on and in the hours of guild-war.open-hours. */
    private SquadBook.Outcome queue(long me, Mode mode) {
        SquadBook.Snapshot squad = book.of(me);
        if (squad == null || squad.getOpener() != me) {
            throw new ApiException(HttpStatus.CONFLICT, "GUILD_SQUAD_NOT_OPENER", "Only the player who opened the squad may do this");
        }
        if (squad.getSize() != GuildWarSettings.RANKED_SIZE) {
            throw new ApiException(HttpStatus.CONFLICT, "GUILD_SQUAD_SIZE", "The queues are for squads of " + GuildWarSettings.RANKED_SIZE
                    + "; a squad of " + squad.getSize() + " plays challenges");
        }
        Instant now = clock.instant();
        if (!switches.isOpen(mode)) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAY_MODE_CLOSED", "The mode " + mode + " is closed now");
        }
        if (!settings.isQueueOpen(now)) {
            throw new ApiException(HttpStatus.CONFLICT, "GUILD_WAR_QUEUE_CLOSED", "The guild queues are closed at this hour");
        }
        return book.queue(me, mode, mode == Mode.GUILD_WAR ? matches.ratingOf(squad.getGuildId()) : 0, now);
    }

    /** A challenge to my guild: my squad and the challenger's, both full and ready, start a friendly guild match. */
    private SquadBook.Group accept(long me, long challengeId) {
        GuildDirectory.Membership guild = player(me);
        ChallengeInfo challenge = challenges.openTo(challengeId, guild.getGuildId());
        if (!switches.isOpen(Mode.GUILD_WAR)) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAY_MODE_CLOSED", "The mode GUILD_WAR is closed now");
        }
        return book.accept(me, challenge.getFrom().getGuildId(), challenge.getPlayersPerSide(), clock.instant());
    }

    /** A member of a guild for guild.treasury-member-hours: who may play guild wars (D165). */
    private GuildDirectory.Membership player(long me) {
        GuildDirectory.Membership guild = directory.of(me);
        if (guild == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "GUILD_NONE", "You aren't in a guild");
        }
        if (!guild.memberFor(guildSettings.treasuryMemberTime(), clock.instant())) {
            throw new ApiException(HttpStatus.CONFLICT, "GUILD_WAR_TOO_NEW", "A member plays guild wars after "
                    + guildSettings.treasuryMemberTime().toHours() + " h in the guild");
        }
        return guild;
    }

    /**
     * The squads are STARTING: their phones see it, and the start thread does the rest. Whatever happens there, the squads don't stay
     * STARTING (and the timer ends a start that hangs after 2 minutes).
     *
     * @param challengeId the accepted challenge, null for a ranked war or a clash
     */
    private void submit(SquadBook.Group group, Long challengeId) {
        for (SquadBook.Snapshot squad : group.getSquads()) {
            pushSquad(squad);
        }
        try {
            starter.execute(() -> {
                try {
                    start(group, challengeId);
                } catch (Throwable t) { // a bug or an Error: the squads must not stay STARTING
                    log.error("Guild match: the start of squads {} broke", squadIds(group), t);
                    push(book.failed(group, Collections.<Long>emptySet(), false));
                }
            });
        } catch (RejectedExecutionException e) { // the lobby stops
            push(book.failed(group, Collections.<Long>emptySet(), true));
        }
    }

    /**
     * On the start thread: the guild match is stored, its room opened and marked in the match, then the tickets are pushed with
     * match.found and the squads with PLAYING. Or the members get squad.failed, then their squads as they are back; a stored match
     * whose starters got no ticket is VOID (NO_ROOM or START_FAILED). Once the tickets are signed the match is played, whatever
     * fails after that: a phone without its match.found gets back in with /play.
     */
    void start(SquadBook.Group group, Long challengeId) {
        List<Long> starters = new ArrayList<>();
        List<GuildMatches.Side> sides = new ArrayList<>();
        for (SquadBook.Snapshot squad : group.getSquads()) {
            starters.addAll(squad.getMembers());
            sides.add(new GuildMatches.Side(squad.getGuildId(), squad.getMembers()));
        }
        Mode mode = group.getMode();
        Map<Long, Integer> versions = new HashMap<>();
        for (Long account : starters) {
            LiveSocket socket = sockets.byAccount(account);
            if (socket != null) {
                versions.put(account, socket.getGameDataVersion());
            }
        }
        long[] stored = {0};
        PlayService.GuildRoom room;
        try {
            room = play.playGuildMatch(mode, starters, versions, new PlayService.GuildMatchStore() {
                @Override
                public NodeApi.Lineup store() {
                    GuildMatches.Created created = matches.create(mode, sides, challengeId);
                    stored[0] = created.getGuildMatchId();
                    return lineup(created);
                }

                @Override
                public boolean opened(long guildMatchId, GameNode node, String roomId) {
                    return matches.reserved(guildMatchId, node.getId(), roomId);
                }
            });
        } catch (RuntimeException e) {
            if (stored[0] != 0) {
                boolean noRoom = e instanceof ApiException && "PLAY_NO_ROOM".equals(((ApiException) e).getCode());
                try {
                    matches.notStarted(stored[0], noRoom);
                } catch (RuntimeException again) {
                    log.error("Guild match {}: not started, and it can't be made VOID now; the timeout does it", stored[0], again);
                }
            }
            failed(group, e);
            return;
        }
        SquadBook.Outcome playing = book.playing(group, room.getGuildMatchId(), clock.instant());
        log.info("Guild match {} ({} {}): squads {} of guilds {} in room {} on node {}", room.getGuildMatchId(), mode,
                challengeId == null ? "from the queue" : "challenge " + challengeId, squadIds(group),
                group.getSquads().stream().map(SquadBook.Snapshot::getGuildId).collect(Collectors.toList()), room.getRoomId(),
                room.getNode().getId());
        for (Map.Entry<Long, PlayAnswer> answer : room.getAnswers().entrySet()) {
            try {
                sockets.push(answer.getKey(), "match.found", answer.getValue()); // first: the phones connect at once
            } catch (RuntimeException e) {
                log.warn("Guild match {}: match.found to {} failed; /play gets it back in", room.getGuildMatchId(), answer.getKey(), e);
            }
        }
        try {
            push(playing);
        } catch (RuntimeException e) {
            log.warn("Guild match {}: the squads with PLAYING weren't pushed", room.getGuildMatchId(), e);
        }
    }

    private void failed(SquadBook.Group group, RuntimeException e) {
        List<Long> notReady = Collections.emptyList();
        String code;
        String message;
        if (e instanceof PartyNotReady || e instanceof GuildWarNotReady) {
            notReady = e instanceof PartyNotReady ? ((PartyNotReady) e).getAccountIds() : ((GuildWarNotReady) e).getAccountIds();
            code = "GUILD_WAR_NOT_READY";
            message = e instanceof GuildWarNotReady ? e.getMessage()
                    : "Every starter needs the lobby open, no game running and the same game data: not ready " + notReady;
        } else if (e instanceof ApiException) {
            code = ((ApiException) e).getCode();
            message = e.getMessage();
        } else {
            log.error("Guild match: the start of squads {} failed", squadIds(group), e);
            code = "PLAY_UNAVAILABLE";
            message = "The guild match can't be started now. Try again in a few seconds";
        }
        log.info("Guild match: squads {} can't start: {} {}", squadIds(group), code, message);
        SquadBook.Outcome back = book.failed(group, new HashSet<>(notReady), !notReady.isEmpty());
        for (SquadBook.Snapshot squad : group.getSquads()) { // the reason, then the squads
            List<Long> own = new ArrayList<>(notReady);
            own.retainAll(squad.getMembers());
            boolean other = own.isEmpty() && !notReady.isEmpty(); // only other guilds' players can't play: none of them named
            sockets.push(squad.getMembers(), "squad.failed", new Failed(code,
                    other ? "Players of another guild can't play now" : message, own));
        }
        push(back);
    }

    private static List<Long> squadIds(SquadBook.Group group) {
        return group.getSquads().stream().map(SquadBook.Snapshot::getSquadId).collect(Collectors.toList());
    }

    private static NodeApi.Lineup lineup(GuildMatches.Created created) {
        List<NodeApi.Side> sides = new ArrayList<>();
        for (int i = 0; i < created.getSides().size(); i++) {
            GuildMatches.Side side = created.getSides().get(i);
            sides.add(new NodeApi.Side(i + 1, side.getGuildId(), side.getAccountIds()));
        }
        return new NodeApi.Lineup(created.getGuildMatchId(), created.isFriendly(), sides);
    }

    /**
     * After the lock of the book: squad.gone to who left, squad.closed to the guild of a squad that ended, then squad to the online
     * members of the guild of a changed squad.
     */
    private void push(SquadBook.Outcome outcome) {
        for (SquadBook.Gone gone : outcome.gone) {
            Map<String, Object> data = new HashMap<>();
            data.put("squadId", gone.getSquadId());
            data.put("reason", gone.getReason());
            sockets.push(gone.getAccountId(), "squad.gone", data);
        }
        for (Map.Entry<Long, Long> ended : outcome.ended.entrySet()) {
            Map<String, Object> data = new HashMap<>();
            data.put("squadId", ended.getKey());
            data.put("guildId", ended.getValue());
            sockets.push(directory.members(ended.getValue()), "squad.closed", data);
        }
        for (SquadBook.Snapshot squad : outcome.changed.values()) {
            pushSquad(squad);
        }
    }

    private void pushSquad(SquadBook.Snapshot squad) {
        Set<Long> to = new LinkedHashSet<>(directory.members(squad.getGuildId()));
        to.addAll(squad.getMembers());
        sockets.push(new ArrayList<>(to), "squad", info(squad));
    }

    private SquadInfo info(SquadBook.Snapshot squad) {
        Map<Long, CardInfo> found = cards.visible(squad.getMembers());
        List<Member> members = new ArrayList<>();
        for (Long member : squad.getMembers()) {
            CardInfo card = found.get(member);
            members.add(new Member(card != null ? card : CardInfo.unknown(member), squad.getReady().contains(member)));
        }
        return new SquadInfo(squad.getSquadId(), squad.getGuildId(), squad.getOpener(), squad.getSize(), squad.getState(),
                squad.getMode() == null ? null : squad.getMode().name(), members, squad.getQueuedAt(), squad.getGuildMatchId(),
                squad.getCreatedAt());
    }

    /** squad {squadId, guildId, opener, size, state, mode, members [{card, ready}], queuedAt, guildMatchId, createdAt}. */
    @Value
    public static class SquadInfo {
        long squadId;
        long guildId;
        long opener;
        int size;
        /** FORMING, QUEUED, STARTING or PLAYING. */
        String state;
        /** The queue or the match: GUILD_WAR or GUILD_CLASH; null while FORMING. */
        String mode;
        List<Member> members;
        /** Only while QUEUED. */
        Instant queuedAt;
        /** Only while PLAYING. */
        Long guildMatchId;
        Instant createdAt;
    }

    @Value
    public static class Member {
        CardInfo card;
        boolean ready;
    }

    /** squad.failed: the start of a guild match failed; accountIds are the squad's own starters that couldn't play (may be empty). */
    @Value
    static class Failed {
        String code;
        String message;
        List<Long> accountIds;
    }
}
