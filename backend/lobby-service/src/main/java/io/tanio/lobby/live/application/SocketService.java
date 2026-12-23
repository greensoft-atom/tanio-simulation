package io.tanio.lobby.live.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.data.Transactions;
import io.tanio.lobby.game.application.GameNodes;
import io.tanio.lobby.game.application.GameSwitchSettings;
import io.tanio.lobby.guild.application.GuildDirectory;
import io.tanio.lobby.live.domain.PresenceSession;
import io.tanio.lobby.live.domain.PresenceSessionRepository;
import io.tanio.lobby.social.application.CardInfo;
import io.tanio.lobby.social.application.CardService;
import io.tanio.lobby.social.application.CatalogService;
import io.tanio.lobby.social.application.FriendRequests;
import io.tanio.lobby.social.application.FriendService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

/**
 * The lobby socket (lobby.md §2, §3, D137): the check at the handshake, the connect with hello, the messages (auth, ping,
 * presence.set here; quick chat, emotes and guild broadcasts in {@link ChatService}, party.* in {@link PartyService}, squad.* in
 * {@link SquadService}), the close, and a timer that checks silence and tokens and works out presence, the parties and the squads
 * every second.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SocketService {

    private static final int MAX_IP = 45;
    private static final int MAX_CLIENT_VERSION = 20;

    private final Sockets sockets;
    private final PresenceBook presence;
    private final PartyService parties;
    private final SquadService squads;
    private final ChatService chat;
    private final CatalogService catalog;
    private final FriendService friends;
    private final CardService cards;
    private final GuildDirectory guilds;
    private final GameNodes nodes;
    private final GameSwitchSettings switches;
    private final SocketLogin logins;
    private final LiveSettings settings;
    private final PresenceSessionRepository rows;
    private final Transactions transactions;
    private final ObjectMapper json;
    private final Clock clock;
    private ScheduledExecutorService timer;

    /** The sockets of the last run are gone: a crash leaves open rows, which are closed here. */
    @PostConstruct
    void start() {
        int closed = transactions.run(() -> rows.closeAllOpen(clock.instant(), "LOBBY_RESTART"));
        if (closed > 0) {
            log.info("Closed {} presence sessions of the last run", closed);
        }
        timer = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "presence");
            thread.setDaemon(true);
            return thread;
        });
        long every = settings.getPresenceEvery().toMillis();
        timer.scheduleWithFixedDelay(this::tick, every, every, TimeUnit.MILLISECONDS);
    }

    /**
     * A release or restart: every phone reconnects after 2–5 s (1001). This event is the first step of a stop; later Tomcat stops and
     * closes the sockets itself, which would look like phones that left.
     */
    @EventListener(ContextClosedEvent.class)
    public void stopping() {
        timer.shutdownNow();
        for (LiveSocket socket : sockets.all()) {
            socket.close(CloseCode.LOBBY_STOP);
        }
    }

    /** The rows whose close handler didn't run any more. */
    @PreDestroy
    void stop() throws InterruptedException {
        transactions.run(() -> rows.closeAllOpen(clock.instant(), CloseCode.LOBBY_STOP.reason()));
        timer.awaitTermination(2, TimeUnit.SECONDS);
    }

    /** The handshake (lobby.md §2, step 3): 401 without a valid token, 403 for a banned or deleted account. */
    public Admission admit(String accessToken) {
        Login login = logins.check(accessToken);
        if (login == null) {
            return new Admission(null, 401);
        }
        if (nodes.isBlocked(login.getAccountId()) || cards.isHidden(login.getAccountId())) {
            return new Admission(null, 403);
        }
        return new Admission(login, 0);
    }

    /**
     * Steps 4 and 5 of lobby.md §2: an older socket of the account is closed with 4409, then hello. A ban that came during the
     * handshake closes it at once: the ban handler marks the account before it looks for the socket.
     */
    public void opened(Connection connection, Login login, String ip, String clientVersion, int gameDataVersion) {
        long accountId = login.getAccountId();
        Instant now = clock.instant();
        PresenceSession row = transactions.run(() -> rows.save(PresenceSession.open(accountId, now, cut(ip, MAX_IP),
                cut(clientVersion, MAX_CLIENT_VERSION))));
        LiveSocket socket = new LiveSocket(connection, login, ip, clientVersion, gameDataVersion, now, row.getId());
        LiveSocket older = sockets.add(socket);
        if (older != null) {
            older.close(CloseCode.REPLACED);
        }
        if (nodes.isBlocked(accountId)) {
            socket.close(CloseCode.BANNED);
            return;
        }
        cards.seen(Collections.singletonList(accountId), now); // an inactive guild leader is found by it (guild.md §1)
        presence.opening(accountId, socket.id());
        presence.socketOpened(accountId, socket.id(), friends.friendIds(accountId), now);
        parties.socketOpened(accountId);
        squads.socketOpened(accountId);
        sockets.hello(socket, hello(accountId, now));
    }

    public void received(String connectionId, String text) {
        LiveSocket socket = sockets.byConnection(connectionId);
        if (socket == null) {
            return; // closed meanwhile
        }
        Instant now = clock.instant();
        socket.heard(now);
        if (!socket.countMessage(now, settings.getMessagesPerSecond())) {
            socket.close(CloseCode.TOO_MANY_MESSAGES);
            return;
        }
        JsonNode message = read(text);
        if (message == null) {
            socket.close(CloseCode.BAD_MESSAGE);
            return;
        }
        Long rid = message.path("rid").canConvertToLong() ? message.get("rid").asLong() : null;
        JsonNode data = message.path("d");
        String type = message.get("t").asText();
        if (type.startsWith("party.")) {
            parties.handle(socket, rid, type, data);
            return;
        }
        if (type.startsWith("squad.")) {
            squads.handle(socket, rid, type, data);
            return;
        }
        switch (type) {
            case "ping":
                sockets.send(socket, "pong", null);
                break;
            case "auth":
                renew(socket, rid, data.path("accessToken").asText(null));
                break;
            case "presence.set":
                setPresence(socket, rid, data.path("status").asText(""), now);
                break;
            case "chat.quick":
            case "emote.send":
                chat.handle(socket, rid, type, data);
                break;
            case "guild.broadcast":
                chat.broadcast(socket, rid, data);
                break;
            default:
                sockets.error(socket, rid, "VALIDATION_FAILED", "Unknown message type " + cut(type, 40));
        }
    }

    /** The close handler of every socket, whoever closed it. */
    public void closed(String connectionId, int code) {
        LiveSocket socket = sockets.byConnection(connectionId);
        if (socket == null) {
            return;
        }
        sockets.remove(socket);
        Instant now = clock.instant();
        presence.socketClosed(socket.getAccountId(), connectionId, now); // a replaced socket (4409) changes nothing there
        parties.socketClosed(socket.getAccountId(), now); // the party keeps the member 60 s; a new socket ends that
        squads.socketClosed(socket.getAccountId(), now); // the same for a squad
        String reason = socket.getClosedBy() != null ? socket.getClosedBy().reason() : CloseCode.reasonOfClient(code);
        transactions.run(() -> rows.close(socket.getRowId(), now, reason));
    }

    /** A ban (4403) or an admin (4410). */
    public boolean close(long accountId, CloseCode code) {
        LiveSocket socket = sockets.byAccount(accountId);
        if (socket == null) {
            return false;
        }
        socket.close(code);
        return true;
    }

    /** The open sockets, the oldest first. */
    public List<SocketInfo> list() {
        Instant now = clock.instant();
        List<SocketInfo> result = new ArrayList<>();
        for (LiveSocket s : sockets.all()) {
            result.add(new SocketInfo(s.getAccountId(), s.getConnectedAt(), s.getIp(), s.getClientVersion(), s.getGameDataVersion(),
                    s.getLastHeardAt(), presence.of(s.getAccountId(), now)));
        }
        result.sort(Comparator.comparing(SocketInfo::getConnectedAt));
        return result;
    }

    /** What the timer does every second; tests call it by hand. */
    public void tick() {
        try {
            Instant now = clock.instant();
            for (LiveSocket socket : sockets.all()) {
                if (now.isAfter(socket.getLastHeardAt().plus(settings.getSilenceLimit()))) {
                    socket.close(CloseCode.SILENT);
                } else if (now.isAfter(socket.getTokenExpiresAt().plus(settings.getTokenGrace()))) {
                    socket.close(CloseCode.TOKEN_EXPIRED);
                }
            }
            presence.tick(nodes.inGame(), now);
        } catch (RuntimeException e) {
            log.error("The presence timer failed", e); // a bug of ours, or MySQL for last_seen_at; the timer must go on
        }
        try { // on its own: a failed presence tick must not keep members in a party
            Instant now = clock.instant();
            parties.tick(now);
            chat.tick(now);
        } catch (RuntimeException e) {
            log.error("The party timer failed", e);
        }
        try {
            squads.tick(clock.instant());
        } catch (RuntimeException e) {
            log.error("The squad timer failed", e);
        }
    }

    /** The newest access token of the same account (lobby.md §2, step 6). The token of another account is an attack or a bug. */
    private void renew(LiveSocket socket, Long rid, String accessToken) {
        Login login = logins.check(accessToken);
        if (login == null) {
            sockets.error(socket, rid, "AUTH_REQUIRED", "The access token is missing, wrong or expired");
        } else if (login.getAccountId() != socket.getAccountId()) {
            socket.close(CloseCode.TOKEN_EXPIRED);
        } else {
            socket.renewed(login.getExpiresAt());
            sockets.ok(socket, rid, null);
        }
    }

    private void setPresence(LiveSocket socket, Long rid, String status, Instant now) {
        if (!status.equals(PresenceInfo.ONLINE) && !status.equals(PresenceInfo.AWAY)) {
            sockets.error(socket, rid, "VALIDATION_FAILED", "status: ONLINE or AWAY");
            return;
        }
        presence.setAway(socket.getAccountId(), status.equals(PresenceInfo.AWAY), now);
        sockets.ok(socket, rid, null);
    }

    /**
     * My card, my friends with presence, my open requests, my party, my guild, the open modes, the catalog version, the squad of my
     * guild (lobby.md §3).
     */
    private Hello hello(long accountId, Instant now) {
        List<FriendEntry> list = new ArrayList<>();
        for (CardInfo card : friends.friends(accountId)) {
            list.add(new FriendEntry(card, presence.of(card.getAccountId(), now)));
        }
        GuildDirectory.Membership guild = guilds.of(accountId);
        return new Hello(cards.visible(accountId).orElse(null), list, friends.requests(accountId), parties.of(accountId),
                guild == null ? null : new GuildEntry(guild.getGuildId(), guild.getTag(), guild.getRole().name()),
                switches.current().getModes(), catalog.current().getVersion(), now, squads.of(accountId));
    }

    /** @return null if it isn't a JSON object with a text t, or has more than the allowed bytes */
    private JsonNode read(String text) {
        int max = settings.getMaxMessageBytes();
        if (text.length() > max || text.getBytes(StandardCharsets.UTF_8).length > max) {
            return null;
        }
        try {
            JsonNode node = json.readTree(text);
            return node != null && node.isObject() && node.path("t").isTextual() ? node : null;
        } catch (IOException e) {
            return null;
        }
    }

    private static String cut(String text, int max) {
        String value = text == null ? "" : text;
        return value.length() <= max ? value : value.substring(0, max);
    }

    /** The answer of the handshake: the login, or the HTTP status of the refusal. */
    @Value
    public static class Admission {
        Login login;
        int refusal;
    }

    @Value
    public static class FriendEntry {
        CardInfo card;
        PresenceInfo presence;
    }

    @Value
    public static class GuildEntry {
        long guildId;
        String tag;
        /** LEADER, VICE or MEMBER. */
        String role;
    }

    @Value
    public static class Hello {
        /** Null until the first ProfileChanged of a new player has arrived (about a second). */
        CardInfo me;
        List<FriendEntry> friends;
        FriendRequests requests;
        /** Null without a party. */
        PartyService.PartyInfo party;
        /** Null without a guild (step 3e); the members come with GET /social/guild. */
        GuildEntry guild;
        List<String> modes;
        /** GET /social/catalog again only when it differs from the kept one. */
        String catalogVersion;
        Instant serverTime;
        /** The squad of my guild for guild wars (D175); null without one. */
        SquadService.SquadInfo squad;
    }
}
