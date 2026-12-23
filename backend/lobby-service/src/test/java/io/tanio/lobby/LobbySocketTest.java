package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.data.Settings;
import io.tanio.game.data.RuleSet;
import io.tanio.lobby.contest.application.TournamentRunner;
import io.tanio.lobby.game.application.GameNodes;
import io.tanio.lobby.game.application.NodeApi;
import io.tanio.lobby.guild.application.GuildChallenges;
import io.tanio.lobby.guild.application.GuildCreation;
import io.tanio.lobby.guild.application.GuildDirectory;
import io.tanio.lobby.guild.application.GuildJoins;
import io.tanio.lobby.guild.application.GuildService;
import io.tanio.lobby.guild.domain.GuildChallenge;
import io.tanio.lobby.guild.domain.JoinPolicy;
import io.tanio.lobby.live.application.SocketService;
import io.tanio.lobby.social.application.FriendService;
import io.tanio.test.NeedsMySql;
import io.tanio.test.TestClock;
import io.tanio.test.TestDatabase;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * The lobby socket through a real Tomcat (lobby.md §2, §3, §7): handshake, hello, messages, limits, presence between friends, the
 * close codes, and the admin endpoints of step 3a. Tokens are "t.account.expiry" here, read by a test decoder.
 */
@NeedsMySql
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"spring.main.banner-mode=off",
        "tanio.internal-token=test-token", "tanio.events.every=1h", "tanio.game.poll-every=1h", "tanio.lobby.presence-every=1h",
        "tanio.lobby.contests-every=PT1H",
        "tanio.game.nodes[0].id=1", "tanio.game.nodes[0].url=http://node-1.test:9101", "tanio.game.ticket-secret=" + ApiTest.TICKET_SECRET})
@Import({LobbySocketTest.Config.class, FakeNodes.class, FakeProfiles.class, FakeGuildFees.class})
class LobbySocketTest {

    private static final long ADMIN = 999_999;
    private static final AtomicLong NEXT_ACCOUNT = new AtomicLong(5000);

    @LocalServerPort
    int port;
    @Autowired
    TestClock clock;
    @Autowired
    JdbcTemplate db;
    @Autowired
    SocketService service;
    @Autowired
    FriendService friends;
    @Autowired
    GuildCreation guildCreation;
    @Autowired
    GuildJoins guildJoins;
    @Autowired
    GuildService guilds;
    @Autowired
    FakeNodes nodes;
    @Autowired
    GameNodes gameNodes;
    @Autowired
    TestRestTemplate http;
    @Autowired
    Settings settings;
    @Autowired
    GuildDirectory directory;
    @Autowired
    ObjectMapper json;
    @Autowired
    GuildChallenges challenges;
    @Autowired
    TournamentRunner runner;
    private final List<Client> clients = new ArrayList<>();

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }

        /** "t.42.1767000000" → account 42, expires then; account 999999 is an admin. Dots: a Bearer header allows no colon. */
        @Bean
        @Primary
        JwtDecoder testTokens() {
            return token -> {
                String[] parts = token.split("\\.");
                if (parts.length != 3 || !parts[0].equals("t")) {
                    throw new BadJwtException("not a test token");
                }
                return Jwt.withTokenValue(token).header("alg", "none").subject(parts[1]).claim("sid", "s" + parts[1])
                        .claim("roles", parts[1].equals(String.valueOf(ADMIN)) ? Collections.singletonList("ADMIN")
                                : Collections.singletonList("PLAYER"))
                        .issuedAt(Instant.EPOCH).expiresAt(Instant.ofEpochSecond(Long.parseLong(parts[2]))).build();
            };
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry settings) throws Exception {
        String name = TestDatabase.create("_socket");
        settings.add("spring.datasource.url", () -> "jdbc:mysql://${tanio.db.host}/" + name + "?${tanio.db.params}");
    }

    @AfterEach
    void closeAll() throws Exception {
        for (Client client : clients) {
            if (client.session != null && client.session.isOpen()) {
                client.session.close();
            }
        }
    }

    @Test
    void theHandshakeChecksTokenBanAndGameData() throws Exception {
        long a = player();
        assertThatThrownBy(() -> connect("/ws/lobby?game_data=1")).hasStackTraceContaining("[401]");
        assertThatThrownBy(() -> connect("/ws/lobby?game_data=1&access_token=nonsense")).hasStackTraceContaining("[401]");
        assertThatThrownBy(() -> connect("/ws/lobby?access_token=" + token(a))).hasStackTraceContaining("[400]");
        long banned = player();
        db.update("UPDATE player_card SET hidden = TRUE WHERE account_id = ?", banned);
        assertThatThrownBy(() -> open(banned)).hasStackTraceContaining("[403]");
        assertThat(open(a).next("hello").at("/d/me/name").asText()).isEqualTo("P" + a + "#0042");
    }

    @Test
    void helloPingAndAnswers() throws Exception {
        long a = player();
        long b = player();
        friends.request(a, null, null, b);
        friends.request(b, null, null, a);
        long c = player();
        friends.request(c, null, null, a);
        Client client = open(a);
        JsonNode hello = client.next("hello").get("d");
        assertThat(hello.at("/friends/0/card/accountId").asLong()).isEqualTo(b);
        assertThat(hello.at("/friends/0/presence/status").asText()).isEqualTo("OFFLINE");
        assertThat(hello.at("/requests/incoming/0/card/accountId").asLong()).isEqualTo(c);
        assertThat(hello.at("/modes/0").asText()).isEqualTo("FFA");
        assertThat(hello.has("serverTime")).isTrue();

        client.send("{\"t\":\"ping\"}");
        assertThat(client.next("pong")).isNotNull();
        client.send("{\"t\":\"dance\",\"rid\":7}");
        JsonNode error = client.next("error");
        assertThat(error.get("rid").asLong()).isEqualTo(7);
        assertThat(error.at("/d/code").asText()).isEqualTo("VALIDATION_FAILED");
        client.send("{\"t\":\"presence.set\",\"rid\":8,\"d\":{\"status\":\"AWAY\"}}");
        assertThat(client.next("ok").get("rid").asLong()).isEqualTo(8);
        assertThat(count("presence_session WHERE account_id = ? AND disconnected_at IS NULL AND client_version = '1.0.3'", a))
                .isEqualTo(1);
    }

    @Test
    void friendsSeeEachOtherAndGetThePushesOfRestChanges() throws Exception {
        long a = player();
        long b = player();
        Client first = open(a);
        first.next("hello");
        Client second = open(b);
        second.next("hello");

        friends.request(b, null, null, a);
        assertThat(first.next("friend.request").at("/d/card/accountId").asLong()).isEqualTo(b);
        friends.request(a, null, null, b);
        assertThat(first.next("friend.request.gone").at("/d/id").asLong()).isPositive();
        JsonNode added = first.next("friend.added").get("d");
        assertThat(added.at("/card/accountId").asLong()).isEqualTo(b);
        assertThat(added.at("/presence/status").asText()).isEqualTo("ONLINE");
        assertThat(second.next("friend.added").at("/d/card/accountId").asLong()).isEqualTo(a);

        nodes.node(1).room("1-7", 1, 0, 20);
        nodes.node(1).session(b, "1-7", true);
        gameNodes.pollAll();
        clock.goForward(Duration.ofSeconds(2));
        service.tick();
        JsonNode inGame = first.next("presence").get("d");
        assertThat(inGame.get("status").asText()).isEqualTo("IN_GAME");
        assertThat(inGame.get("roomId").asText()).isEqualTo("1-7");

        nodes.node(1).sessions.clear();
        gameNodes.pollAll();
        second.session.close();
        second.closed.get(5, TimeUnit.SECONDS);
        awaitClosedRow(b); // the client may hear the close before the server has handled it
        clock.goForward(Duration.ofSeconds(2));
        service.tick();
        assertThat(first.next("presence").at("/d/status").asText()).as("10 s after the socket").isEqualTo("ONLINE");
        clock.goForward(Duration.ofSeconds(11));
        service.tick();
        assertThat(first.next("presence").at("/d/status").asText()).isEqualTo("OFFLINE");
        assertThat(db.queryForObject("SELECT last_seen_at IS NOT NULL FROM player_card WHERE account_id = ?", Boolean.class, b)).isTrue();

        friends.remove(a, b);
        assertThat(first.next("friend.removed").at("/d/accountId").asLong()).isEqualTo(b);
    }

    @Test
    void aSecondSocketReplacesTheFirstWithoutGoingOffline() throws Exception {
        long a = player();
        long b = player();
        friends.request(a, null, null, b);
        friends.request(b, null, null, a);
        Client watcher = open(b);
        watcher.next("hello");
        Client first = open(a);
        first.next("hello");
        assertThat(watcher.next("presence").at("/d/status").asText()).isEqualTo("ONLINE");

        Client second = open(a);
        second.next("hello");
        assertThat(first.closed.get(5, TimeUnit.SECONDS).getCode()).isEqualTo(4409);
        clock.goForward(Duration.ofSeconds(30));
        service.tick();
        second.send("{\"t\":\"ping\"}");
        second.next("pong");
        assertThat(watcher.pending()).as("no OFFLINE and no new ONLINE").noneMatch(f -> f.path("t").asText().equals("presence"));
        assertThat(db.queryForObject("SELECT disconnect_reason FROM presence_session WHERE account_id = ? AND disconnected_at IS NOT NULL",
                String.class, a)).isEqualTo("REPLACED");
    }

    @Test
    void limitsSilenceAndTokens() throws Exception {
        Client big = open(player());
        big.next("hello");
        char[] text = new char[5000];
        Arrays.fill(text, 'x');
        big.send("{\"t\":\"ping\",\"d\":\"" + new String(text) + "\"}");
        assertThat(big.closed.get(5, TimeUnit.SECONDS).getCode()).isEqualTo(4400);

        Client chatty = open(player());
        chatty.next("hello");
        for (int i = 0; i < 25; i++) {
            chatty.send("{\"t\":\"ping\"}");
        }
        assertThat(chatty.closed.get(5, TimeUnit.SECONDS).getCode()).isEqualTo(4429);

        Client silent = open(player());
        silent.next("hello");
        clock.goForward(Duration.ofSeconds(46));
        service.tick();
        assertThat(silent.closed.get(5, TimeUnit.SECONDS).getCode()).isEqualTo(4408);

        long d = player();
        Client renewing = connect("/ws/lobby?game_data=1&access_token=" + token(d, Duration.ofSeconds(30)));
        renewing.next("hello");
        long e = player();
        Client expiring = connect("/ws/lobby?game_data=1&access_token=" + token(e, Duration.ofSeconds(30)));
        expiring.next("hello");
        clock.goForward(Duration.ofSeconds(40));
        renewing.send("{\"t\":\"auth\",\"rid\":1,\"d\":{\"accessToken\":\"" + token(d, Duration.ofMinutes(30)) + "\"}}");
        assertThat(renewing.next("ok").get("rid").asLong()).isEqualTo(1);
        ping(expiring);
        clock.goForward(Duration.ofSeconds(40));
        ping(renewing);
        ping(expiring);
        clock.goForward(Duration.ofSeconds(15)); // 95 s: both first tokens expired more than 60 s ago, nobody was silent 45 s
        service.tick();
        assertThat(expiring.closed.get(5, TimeUnit.SECONDS).getCode()).isEqualTo(4401);
        ping(renewing);
    }

    @Test
    void aBanClosesTheSocketAtOnce() throws Exception {
        long a = player();
        Client client = open(a);
        client.next("hello");
        String event = "{\"eventId\": \"" + UUID.randomUUID() + "\", \"type\": \"AccountStatusChanged\", \"aggregateId\": " + a
                + ", \"occurredAt\": \"2026-12-22T12:00:00Z\", \"payload\": {\"status\": \"BANNED\"}}";
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Internal-Token", "test-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        http.postForEntity("/internal/events", new HttpEntity<>("{\"events\": [" + event + "]}", headers), String.class);
        assertThat(client.closed.get(5, TimeUnit.SECONDS).getCode()).isEqualTo(4403);
        assertThatThrownBy(() -> open(a)).as("the lobby remembers the ban").hasStackTraceContaining("[403]");
    }

    @Test
    void adminNoticeListAndClose() throws Exception {
        long a = player();
        Client client = open(a);
        client.next("hello");
        ResponseEntity<String> notice = admin("/api/v1/admin/lobby/notices",
                "{\"text\": \"Restart in 10 minutes\", \"reason\": \"weekly restart\"}");
        assertThat(notice.getStatusCodeValue()).isEqualTo(200);
        JsonNode notify = client.next("notify").get("d");
        assertThat(notify.get("kind").asText()).isEqualTo("NOTICE");
        assertThat(notify.at("/data/text").asText()).isEqualTo("Restart in 10 minutes");

        JsonNode list = json.readTree(http.exchange("/api/v1/admin/lobby/sockets", HttpMethod.GET,
                new HttpEntity<>(adminHeaders()), String.class).getBody());
        assertThat(list.findValuesAsText("accountId")).contains(String.valueOf(a));

        assertThat(admin("/api/v1/admin/lobby/sockets/" + a + "/close", "{\"reason\": \"test of the close\"}").getBody())
                .contains("\"closed\":true");
        assertThat(client.closed.get(5, TimeUnit.SECONDS).getCode()).isEqualTo(4410);
        assertThat(count("admin_audit WHERE action = 'SOCKET_CLOSE' AND target_id = ?", String.valueOf(a))).isEqualTo(1);
    }

    @Test
    void aPartyOfFourIsInOneRoomWithinASecond() throws Exception {
        nodes.node(1);
        gameNodes.pollAll();
        long leader = player();
        List<Long> others = Arrays.asList(player(), player(), player());
        Client lead = open(leader);
        assertThat(lead.next("hello").at("/d/catalogVersion").asText()).hasSize(16);
        List<Client> members = new ArrayList<>();
        for (Long other : others) {
            friends.request(leader, null, null, other);
            friends.request(other, null, null, leader);
            Client member = open(other);
            member.next("hello");
            members.add(member);
        }
        int rid = 1;
        for (int i = 0; i < others.size(); i++) {
            lead.send("{\"t\":\"party.invite\",\"rid\":" + rid + ",\"d\":{\"accountId\":" + others.get(i) + "}}");
            long inviteId = lead.next("ok").at("/d/inviteId").asLong();
            JsonNode invited = members.get(i).next("party.invited").get("d");
            assertThat(invited.get("inviteId").asLong()).isEqualTo(inviteId);
            assertThat(invited.at("/from/accountId").asLong()).isEqualTo(leader);
            members.get(i).send("{\"t\":\"party.accept\",\"rid\":" + (100 + rid) + ",\"d\":{\"inviteId\":" + inviteId + "}}");
            members.get(i).next("ok");
            rid++;
        }
        assertThat(partyOf(lead, 4).get("leader").asLong()).isEqualTo(leader);
        assertThat(lead.pending()).isEmpty();

        long start = System.nanoTime();
        lead.send("{\"t\":\"party.play\",\"rid\":50,\"d\":{\"mode\":\"FFA\"}}");
        String room = lead.next("match.found").at("/d/ticket").asText();
        for (Client member : members) {
            assertThat(member.next("match.found").at("/d/mode").asText()).isEqualTo("FFA");
        }
        assertThat(lead.next("ok").get("rid").asLong()).isEqualTo(50);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).as("lobby.md §10: within 1 s").isLessThan(Duration.ofSeconds(1));
        assertThat(room).isNotEmpty();
        String all = leader + "," + others.get(0) + "," + others.get(1) + "," + others.get(2);
        assertThat(nodes.node(1).reservations).as("one reservation for all four").anyMatch(r -> r.endsWith(":" + all));

        members.get(0).send("{\"t\":\"party.play\",\"rid\":51,\"d\":{\"mode\":\"FFA\"}}");
        assertThat(members.get(0).next("error").at("/d/code").asText()).isEqualTo("PARTY_NOT_LEADER");
    }

    @Test
    void quickChatAndEmotesReachFriendsAndThePartyButNeverABlockedPlayer() throws Exception {
        long a = player();
        long b = player();
        long c = player();
        friends.request(a, null, null, b);
        friends.request(b, null, null, a);
        friends.request(a, null, null, c);
        friends.request(c, null, null, a);
        Client first = open(a);
        first.next("hello");
        Client second = open(b);
        second.next("hello");
        Client third = open(c);
        third.next("hello");
        first.send("{\"t\":\"party.invite\",\"rid\":1,\"d\":{\"accountId\":" + b + "}}");
        long inviteId = first.next("ok").at("/d/inviteId").asLong();
        second.send("{\"t\":\"party.accept\",\"rid\":2,\"d\":{\"inviteId\":" + inviteId + "}}");
        partyOf(second, 2);

        first.send("{\"t\":\"chat.quick\",\"rid\":3,\"d\":{\"to\":\"friend:" + c + "\",\"phraseId\":1}}");
        JsonNode chat = third.next("chat.quick").get("d");
        assertThat(chat.get("from").asLong()).isEqualTo(a);
        assertThat(chat.get("channel").asText()).isEqualTo("friend");
        assertThat(chat.get("phraseId").asInt()).isEqualTo(1);
        first.send("{\"t\":\"emote.send\",\"rid\":4,\"d\":{\"to\":\"party\",\"emoteId\":2}}");
        assertThat(second.next("emote").at("/d/channel").asText()).isEqualTo("party");
        first.send("{\"t\":\"chat.quick\",\"rid\":5,\"d\":{\"to\":\"friend:" + c + "\",\"phraseId\":999}}");
        assertThat(first.next("error").at("/d/code").asText()).as("not in the catalog").isEqualTo("VALIDATION_FAILED");
        for (int i = 0; i < 3; i++) {
            first.send("{\"t\":\"emote.send\",\"rid\":" + (10 + i) + ",\"d\":{\"to\":\"party\",\"emoteId\":1}}");
            first.next("ok");
        }
        first.send("{\"t\":\"emote.send\",\"rid\":20,\"d\":{\"to\":\"party\",\"emoteId\":1}}");
        assertThat(first.next("error").at("/d/code").asText()).as("the 6th in 5 s").isEqualTo("CHAT_TOO_OFTEN");
        clock.goForward(Duration.ofSeconds(5));

        friends.block(b, a);
        assertThat(second.next("party.gone").at("/d/reason").asText()).as("a member who blocks leaves").isEqualTo("LEFT");
        assertThat(first.next("party.gone").at("/d/reason").asText()).isEqualTo("ENDED");
        first.send("{\"t\":\"chat.quick\",\"rid\":30,\"d\":{\"to\":\"friend:" + b + "\",\"phraseId\":1}}");
        assertThat(first.next("error").at("/d/code").asText()).isEqualTo("VALIDATION_FAILED");
        first.send("{\"t\":\"emote.send\",\"rid\":31,\"d\":{\"to\":\"party\",\"emoteId\":1}}");
        assertThat(first.next("error").at("/d/code").asText()).isEqualTo("VALIDATION_FAILED");
        first.send("{\"t\":\"party.invite\",\"rid\":32,\"d\":{\"accountId\":" + b + "}}");
        assertThat(first.next("error").at("/d/code").asText()).isEqualTo("PARTY_INVITE_NOT_POSSIBLE");
        assertThat(untilPong(second)).as("nothing of the blocked player")
                .noneMatch(f -> f.path("t").asText().matches("chat.quick|emote|party.invited"));
    }

    @Test
    void aBlockOlderThanThePartyKeepsTwoPlayersApartAndMembersSeeEachOthersPresence() throws Exception {
        long a = player();
        long b = player();
        long host = player();
        long d = player();
        friends.block(a, b); // long before the party
        for (long other : new long[] {a, b, d}) {
            friends.request(host, null, null, other);
            friends.request(other, null, null, host);
        }
        friends.request(a, null, null, d);
        friends.request(d, null, null, a);
        Client blocker = open(a);
        blocker.next("hello");
        Client blocked = open(b);
        blocked.next("hello");
        Client leader = open(host);
        leader.next("hello");
        Client mover = open(d);
        mover.next("hello");

        leader.send("{\"t\":\"party.invite\",\"rid\":1,\"d\":{\"accountId\":" + a + "}}");
        long toBlocker = leader.next("ok").at("/d/inviteId").asLong();
        leader.send("{\"t\":\"party.invite\",\"rid\":2,\"d\":{\"accountId\":" + b + "}}");
        long toBlocked = leader.next("ok").at("/d/inviteId").asLong();
        blocked.send("{\"t\":\"party.accept\",\"rid\":3,\"d\":{\"inviteId\":" + toBlocked + "}}");
        partyOf(blocked, 2);
        blocker.send("{\"t\":\"party.accept\",\"rid\":4,\"d\":{\"inviteId\":" + toBlocker + "}}");
        assertThat(blocker.next("error").at("/d/code").asText()).as("a member is blocked").isEqualTo("PARTY_INVITE_GONE");
        leader.send("{\"t\":\"party.invite\",\"rid\":5,\"d\":{\"accountId\":" + a + "}}");
        assertThat(leader.next("error").at("/d/code").asText()).isEqualTo("PARTY_INVITE_NOT_POSSIBLE");

        leader.send("{\"t\":\"party.invite\",\"rid\":6,\"d\":{\"accountId\":" + d + "}}");
        long toMover = leader.next("ok").at("/d/inviteId").asLong();
        blocker.send("{\"t\":\"party.invite\",\"rid\":9,\"d\":{\"accountId\":" + d + "}}"); // before d is in a party
        long toNew = blocker.next("ok").at("/d/inviteId").asLong();
        mover.send("{\"t\":\"party.accept\",\"rid\":7,\"d\":{\"inviteId\":" + toMover + "}}");
        JsonNode three = partyOf(blocked, 3);
        assertThat(three.at("/members/2/card/accountId").asLong()).isEqualTo(d);
        assertThat(three.at("/members/2/presence/status").asText()).isEqualTo("ONLINE");
        clock.goForward(Duration.ofSeconds(2));
        mover.send("{\"t\":\"presence.set\",\"rid\":8,\"d\":{\"status\":\"AWAY\"}}");
        JsonNode away = blocked.next("presence").get("d");
        assertThat(away.get("accountId").asLong()).as("a party member who isn't a friend").isEqualTo(d);
        assertThat(away.get("status").asText()).isEqualTo("AWAY");

        mover.send("{\"t\":\"party.accept\",\"rid\":10,\"d\":{\"inviteId\":" + toNew + "}}");
        long old = three.get("partyId").asLong();
        assertThat(mover.next("party.gone").at("/d/partyId").asLong()).isEqualTo(old);
        JsonNode moved = mover.next("party").get("d");
        assertThat(moved.get("partyId").asLong()).as("the new party comes after party.gone of the old").isNotEqualTo(old);
        assertThat(moved.get("leader").asLong()).isEqualTo(a);
    }

    /** The newest party push with this many members. */
    @Test
    void theGuildChannelAndBroadcastsReachMembersButNotABlockedOneAndAKickedMemberLosesThemAtOnce() throws Exception {
        long leader = player();
        long member = player();
        long blocker = player();
        long kicked = player();
        db.update("UPDATE player_card SET level = 10 WHERE account_id = ?", leader);
        long guildId = guildCreation.create(leader, "Socket Guild", "SG", JoinPolicy.OPEN).getGuild().getGuildId();
        for (long account : new long[] {member, blocker, kicked}) {
            guildJoins.join(account, guildId);
        }
        friends.block(blocker, member);
        Client lead = open(leader);
        assertThat(lead.next("hello").at("/d/guild/tag").asText()).isEqualTo("SG");
        Client second = open(member);
        assertThat(second.next("hello").at("/d/guild/role").asText()).isEqualTo("MEMBER");
        Client third = open(blocker);
        third.next("hello");
        Client fourth = open(kicked);
        fourth.next("hello");

        second.send("{\"t\":\"chat.quick\",\"rid\":1,\"d\":{\"to\":\"guild\",\"phraseId\":3}}");
        second.next("ok");
        JsonNode chat = lead.next("chat.quick").get("d");
        assertThat(chat.get("channel").asText()).isEqualTo("guild");
        assertThat(chat.get("from").asLong()).isEqualTo(member);
        assertThat(fourth.next("chat.quick").at("/d/phraseId").asInt()).isEqualTo(3);

        second.send("{\"t\":\"guild.broadcast\",\"rid\":2,\"d\":{\"phraseId\":1}}");
        assertThat(second.next("error").at("/d/code").asText()).as("a member").isEqualTo("GUILD_NOT_ALLOWED");
        lead.send("{\"t\":\"guild.broadcast\",\"rid\":3,\"d\":{\"emoteId\":9}}");
        lead.next("ok");
        JsonNode broadcast = second.next("guild.broadcast").get("d");
        assertThat(broadcast.get("from").asLong()).isEqualTo(leader);
        assertThat(broadcast.get("emoteId").asInt()).isEqualTo(9);
        assertThat(third.next("guild.broadcast").at("/d/emoteId").asInt()).isEqualTo(9);
        lead.send("{\"t\":\"guild.broadcast\",\"rid\":4,\"d\":{\"phraseId\":1}}");
        assertThat(lead.next("error").at("/d/code").asText()).as("one per guild in 10 s").isEqualTo("CHAT_TOO_OFTEN");

        guilds.kick(leader, kicked);
        assertThat(fourth.next("notify").at("/d/kind").asText()).isEqualTo("GUILD_KICKED");
        assertThat(second.next("guild.updated").at("/d/guildId").asLong()).isEqualTo(guildId);
        fourth.send("{\"t\":\"chat.quick\",\"rid\":5,\"d\":{\"to\":\"guild\",\"phraseId\":1}}");
        assertThat(fourth.next("error").at("/d/code").asText()).as("out of the channel at once").isEqualTo("VALIDATION_FAILED");
        second.send("{\"t\":\"chat.quick\",\"rid\":6,\"d\":{\"to\":\"guild\",\"phraseId\":2}}");
        assertThat(lead.next("chat.quick").at("/d/phraseId").asInt()).isEqualTo(2);

        assertThat(untilPong(third)).as("nothing of the blocked member").noneMatch(f -> f.path("t").asText().equals("chat.quick"));
        assertThat(untilPong(fourth)).as("nothing after the kick").noneMatch(f -> f.path("t").asText().equals("chat.quick"));

        lead.send("{\"t\":\"party.invite\",\"rid\":7,\"d\":{\"accountId\":" + member + "}}");
        lead.next("ok");
        assertThat(second.next("party.invited").at("/d/from/accountId").asLong()).as("a guild mate, not a friend").isEqualTo(leader);
        lead.send("{\"t\":\"party.invite\",\"rid\":8,\"d\":{\"accountId\":" + kicked + "}}");
        assertThat(lead.next("error").at("/d/code").asText()).isEqualTo("PARTY_INVITE_NOT_POSSIBLE");

        JsonNode mine = json.readTree(http.exchange("/api/v1/social/guild", HttpMethod.GET, new HttpEntity<>(headers(blocker)),
                String.class).getBody());
        for (JsonNode m : mine.get("members")) {
            long id = m.at("/card/accountId").asLong();
            assertThat(m.at("/presence/status").asText()).as("presence of " + id)
                    .isEqualTo(id == member ? "" : "ONLINE"); // the blocked member's presence isn't shown
        }
    }

    @Test
    void twoQueuedSquadsGetOneGuildWarRoomAndFormAgainWhenTheMatchEnds() throws Exception {
        guildWar(true);
        try {
            WarGuild a = warGuild("WA");
            WarGuild b = warGuild("WB");
            long squadA = readySquad(a);
            a.lead().send("{\"t\":\"squad.queue\",\"rid\":10}");
            a.lead().next("ok");
            readySquad(b);
            b.phones.get(2).send("{\"t\":\"squad.queue\",\"rid\":11}");
            assertThat(b.phones.get(2).next("error").at("/d/code").asText()).isEqualTo("GUILD_SQUAD_NOT_OPENER");
            Client late = open(b.members.get(3)); // a second socket of a member: hello has the squad
            assertThat(late.next("hello").at("/d/squad/members").size()).isEqualTo(5);
            b.lead().send("{\"t\":\"squad.queue\",\"rid\":12}");
            b.lead().next("ok");

            service.tick();
            for (WarGuild g : Arrays.asList(a, b)) {
                for (int i = 0; i < 5; i++) {
                    Client phone = i == 3 && g == b ? late : g.phones.get(i);
                    assertThat(phone.next("match.found").at("/d/mode").asText()).isEqualTo("GUILD_WAR");
                }
            }
            NodeApi.Lineup lineup = nodes.node(1).lineups.get(nodes.node(1).lineups.size() - 1);
            assertThat(lineup.isFriendly()).isFalse();
            assertThat(lineup.getSides().get(0).getGuildId()).as("queued first: Blue").isEqualTo(a.guildId);
            assertThat(lineup.getSides().get(1).getAccountIds()).containsExactlyElementsOf(b.members);
            JsonNode playing = squadIn(a.phones.get(4), "PLAYING", 5);
            long guildMatchId = playing.get("guildMatchId").asLong();
            assertThat(guildMatchId).isEqualTo(lineup.getGuildMatchId());
            JsonNode list = json.readTree(http.exchange("/api/v1/admin/lobby/squads", HttpMethod.GET, new HttpEntity<>(adminHeaders()),
                    String.class).getBody());
            assertThat(list.findValues("state").stream().map(JsonNode::asText)).contains("PLAYING");

            String voidPath = "/api/v1/admin/lobby/guild-matches/" + guildMatchId + "/void";
            assertThat(admin(voidPath, "{\"reason\":\"a test\"}").getStatusCodeValue()).isEqualTo(200);
            JsonNode again = squadIn(a.lead(), "FORMING", 1);
            assertThat(again.get("members").size()).as("the match ended: only the opener is ready").isEqualTo(5);

            b.lead().send("{\"t\":\"squad.close\",\"rid\":13}");
            b.lead().next("ok");
            assertThat(b.phones.get(1).next("squad.gone").at("/d/reason").asText()).isEqualTo("CLOSED");
            assertThat(b.phones.get(2).next("squad.closed").at("/d/guildId").asLong()).isEqualTo(b.guildId);
            assertThat(admin("/api/v1/admin/lobby/squads/" + squadA + "/break", "{\"reason\":\"a test\"}").getBody())
                    .contains("\"broken\":true");
            assertThat(a.phones.get(3).next("squad.gone").at("/d/reason").asText()).isEqualTo("BROKEN");
            assertThat(count("admin_audit WHERE action = 'SQUAD_BREAK' AND target_id = ?", String.valueOf(squadA))).isEqualTo(1);
        } finally {
            guildWar(false);
        }
    }

    @Test
    void aTournamentOpensTheSquadsOfAGameItsRosterJoinsAndTheReadyOnesStartItAndTheSquadsEndWithTheMatch() throws Exception {
        guildWar(true);
        long contestId = 0;
        try {
            WarGuild a = warGuild("TA");
            WarGuild b = warGuild("TB");
            readySquad(a);
            a.lead().send("{\"t\":\"squad.queue\",\"rid\":10}");
            a.lead().next("ok");
            Instant starts = clock.instant().plus(Duration.ofMinutes(2)).truncatedTo(ChronoUnit.SECONDS);
            contestId = tournament(starts, a, b);

            runner.runDue(clock.instant());
            JsonNode soon = a.lead().next("notify").get("d");
            assertThat(soon.get("kind").asText()).isEqualTo("CONTEST_MATCH_SOON");
            assertThat(soon.at("/data/opponent/guildId").asLong()).isEqualTo(b.guildId);
            assertThat(soon.at("/data/finalSlot").asBoolean()).as("a bracket of 2: the final").isTrue();
            assertThat(a.phones.get(1).next("squad.gone").at("/d/reason").asText()).as("the queued squad closes").isEqualTo("CONTEST");
            JsonNode squad = tournamentSquad(a.phones.get(2));
            assertThat(squad.get("opener").asLong()).isZero();
            assertThat(squad.get("members")).isEmpty();
            assertThat(squad.at("/tournament/contestId").asLong()).isEqualTo(contestId);
            assertThat(squad.at("/tournament/gameNo").asInt()).isEqualTo(1);
            assertThat(Instant.parse(squad.at("/tournament/dueAt").asText())).isEqualTo(starts);

            a.phones.get(4).send("{\"t\":\"squad.join\",\"rid\":1}");
            assertThat(a.phones.get(4).next("error").at("/d/code").asText()).as("not on the roster").isEqualTo("GUILD_SQUAD_ROSTER");
            for (WarGuild g : Arrays.asList(a, b)) {
                for (int i = 0; i < (g == a ? 4 : 5); i++) {
                    Client phone = g.phones.get(i);
                    phone.send("{\"t\":\"squad.join\",\"rid\":2}");
                    phone.next("ok");
                    phone.send("{\"t\":\"squad.ready\",\"rid\":3,\"d\":{\"ready\":true}}");
                    phone.next("ok");
                }
            }
            a.lead().send("{\"t\":\"squad.close\",\"rid\":4}");
            assertThat(a.lead().next("error").at("/d/code").asText()).isEqualTo("GUILD_SQUAD_NOT_OPENER");
            service.tick();
            assertThat(squadIn(b.lead(), "FORMING", 5)).as("one squad isn't full: no start before the 2 minutes").isNotNull();

            clock.goForward(Duration.between(clock.instant(), starts.plus(Duration.ofMinutes(2))));
            for (WarGuild g : Arrays.asList(a, b)) {
                for (Client phone : g.phones) {
                    ping(phone); // not silent after the minutes that went by
                }
            }
            service.tick();
            for (WarGuild g : Arrays.asList(a, b)) {
                for (int i = 0; i < (g == a ? 4 : 5); i++) {
                    assertThat(g.phones.get(i).next("match.found").at("/d/mode").asText()).isEqualTo("GUILD_WAR");
                }
            }
            NodeApi.Lineup lineup = nodes.node(1).lineups.get(nodes.node(1).lineups.size() - 1);
            assertThat(lineup.getSides().get(0).getAccountIds()).as("the ready ones").containsExactlyElementsOf(a.members.subList(0, 4));
            long guildMatchId = squadIn(a.phones.get(3), "PLAYING", 4).get("guildMatchId").asLong();
            assertThat(lineup.getGuildMatchId()).isEqualTo(guildMatchId);
            assertThat(db.queryForObject("SELECT status FROM contest_bracket WHERE contest_id = ?", String.class, contestId))
                    .isEqualTo("PLAYING");

            String voidPath = "/api/v1/admin/lobby/guild-matches/" + guildMatchId + "/void";
            assertThat(admin(voidPath, "{\"reason\":\"a test\"}").getStatusCodeValue()).isEqualTo(200);
            assertThat(b.phones.get(2).next("squad.gone").at("/d/reason").asText()).as("its match ended").isEqualTo("CONTEST");
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (!"WAITING 1".equals(db.queryForObject("SELECT CONCAT(status, ' ', wins_a) FROM contest_bracket WHERE contest_id = ?",
                    String.class, contestId))) {
                assertThat(System.nanoTime()).as("a void game goes to the better seed").isLessThan(end);
                Thread.sleep(20);
            }
        } finally {
            guildWar(false);
            db.update("UPDATE contest SET status = 'CANCELLED' WHERE id = ?", contestId);
            runner.runDue(clock.instant());
        }
    }

    @Test
    void anAcceptedChallengeStartsAFriendlyMatchAndAFailedStartTellsBothSquads() throws Exception {
        guildWar(true);
        try {
            WarGuild a = warGuild("WC");
            WarGuild b = warGuild("WD");
            long fresh = player();
            guildJoins.join(fresh, b.guildId);
            Client freshPhone = open(fresh);
            freshPhone.next("hello");
            freshPhone.send("{\"t\":\"squad.join\",\"rid\":1}");
            assertThat(freshPhone.next("error").at("/d/code").asText()).isEqualTo("GUILD_WAR_TOO_NEW");
            readySquad(a);
            readySquad(b);
            HttpHeaders headers = headers(a.members.get(0));
            headers.setContentType(MediaType.APPLICATION_JSON);
            JsonNode challenge = json.readTree(http.postForEntity("/api/v1/social/guild/challenges", new HttpEntity<>("{\"guildId\":"
                    + b.guildId + ",\"playersPerSide\":5}", headers), String.class).getBody());
            long challengeId = challenge.get("challengeId").asLong();
            JsonNode notice = b.lead().next("notify").get("d");
            assertThat(notice.get("kind").asText()).isEqualTo("GUILD_CHALLENGE");

            String accept = "{\"t\":\"squad.accept\",\"rid\":20,\"d\":{\"challengeId\":" + challengeId + "}}";
            b.phones.get(1).send(accept);
            assertThat(b.phones.get(1).next("error").at("/d/code").asText()).isEqualTo("GUILD_SQUAD_NOT_OPENER");
            nodes.node(1).refusals.add("NODE_FULL");
            b.lead().send(accept);
            b.lead().next("ok");
            JsonNode failed = a.phones.get(2).next("squad.failed").get("d");
            assertThat(failed.get("code").asText()).isEqualTo("PLAY_NO_ROOM");
            assertThat(failed.get("accountIds")).as("nobody's fault").isEmpty();
            assertThat(b.lead().next("squad.failed").at("/d/code").asText()).isEqualTo("PLAY_NO_ROOM");
            squadIn(b.lead(), "FORMING", 5);
            assertThat(db.queryForObject("SELECT status FROM guild_challenge WHERE id = ?", String.class, challengeId)).isEqualTo("OPEN");

            b.lead().send(accept);
            b.lead().next("ok");
            for (WarGuild g : Arrays.asList(a, b)) {
                for (Client phone : g.phones) {
                    assertThat(phone.next("match.found").at("/d/mode").asText()).isEqualTo("GUILD_WAR");
                }
            }
            NodeApi.Lineup lineup = nodes.node(1).lineups.get(nodes.node(1).lineups.size() - 1);
            assertThat(lineup.isFriendly()).isTrue();
            assertThat(lineup.getSides().get(0).getGuildId()).as("who challenged: Blue").isEqualTo(a.guildId);
            assertThat(db.queryForObject("SELECT status FROM guild_challenge WHERE id = ?", String.class, challengeId))
                    .isEqualTo("ACCEPTED");
        } finally {
            guildWar(false);
        }
    }

    @Test
    void anAgreedChallengeAtATimeRemindsBothGuildsAndStartsInItsWindowWithItsRules() throws Exception {
        guildWar(true);
        try {
            WarGuild a = warGuild("WG");
            WarGuild b = warGuild("WH");
            readySquad(a);
            readySquad(b);
            Instant at = clock.instant().truncatedTo(ChronoUnit.MINUTES).plus(Duration.ofMinutes(30));
            HttpHeaders headers = headers(a.members.get(0));
            headers.setContentType(MediaType.APPLICATION_JSON);
            JsonNode challenge = json.readTree(http.postForEntity("/api/v1/social/guild/challenges", new HttpEntity<>("{\"guildId\":"
                    + b.guildId + ",\"playersPerSide\":5,\"ruleSet\":\"DOMINATION\",\"statPolicy\":\"EQUAL\",\"startsAt\":\"" + at
                    + "\"}", headers), String.class).getBody());
            long challengeId = challenge.get("challengeId").asLong();
            assertThat(b.lead().next("notify").at("/d/kind").asText()).isEqualTo("GUILD_CHALLENGE");
            String accept = "{\"t\":\"squad.accept\",\"rid\":30,\"d\":{\"challengeId\":" + challengeId + "}}";
            b.lead().send(accept);
            assertThat(b.lead().next("error").at("/d/code").asText()).as("agreed first").isEqualTo("GUILD_CHALLENGE_NOT_YET");

            assertThat(http.exchange("/api/v1/social/guild/challenges/" + challengeId + "/agree", HttpMethod.POST,
                    new HttpEntity<>(headers(b.members.get(0))), String.class).getStatusCodeValue()).isEqualTo(200);
            assertThat(a.lead().next("notify").at("/d/kind").asText()).isEqualTo("GUILD_CHALLENGE_AGREED");
            b.lead().send(accept);
            assertThat(b.lead().next("error").at("/d/code").asText()).as("30 min before").isEqualTo("GUILD_CHALLENGE_NOT_YET");

            clock.goForward(Duration.between(clock.instant(), at.minus(GuildChallenge.PLAY_BEFORE)).plusSeconds(1));
            challenges.remind();
            for (WarGuild g : Arrays.asList(a, b)) {
                for (Client phone : g.phones) {
                    JsonNode soon = phone.next("notify").get("d");
                    assertThat(soon.get("kind").asText()).as("every member").isEqualTo("GUILD_CHALLENGE_SOON");
                    assertThat(soon.at("/data/challengeId").asLong()).isEqualTo(challengeId);
                }
            }
            b.lead().send(accept);
            b.lead().next("ok");
            for (WarGuild g : Arrays.asList(a, b)) {
                for (Client phone : g.phones) {
                    assertThat(phone.next("match.found").at("/d/mode").asText()).isEqualTo("GUILD_WAR");
                }
            }
            NodeApi.Lineup lineup = nodes.node(1).lineups.get(nodes.node(1).lineups.size() - 1);
            assertThat(lineup.getRuleSet()).isEqualTo(RuleSet.DOMINATION);
            assertThat(count("guild_match WHERE id = ? AND kind = 'CHALLENGE' AND rule_set = 'DOMINATION' AND stat_policy = 'EQUAL'",
                    lineup.getGuildMatchId())).isEqualTo(1);
            assertThat(db.queryForObject("SELECT status FROM guild_challenge WHERE id = ?", String.class, challengeId))
                    .isEqualTo("ACCEPTED");

            HttpHeaders back = headers(b.members.get(0));
            back.setContentType(MediaType.APPLICATION_JSON);
            long other = json.readTree(http.postForEntity("/api/v1/social/guild/challenges", new HttpEntity<>("{\"guildId\":"
                    + a.guildId + ",\"playersPerSide\":5}", back), String.class).getBody()).get("challengeId").asLong();
            assertThat(a.lead().next("notify").at("/d/kind").asText()).isEqualTo("GUILD_CHALLENGE");
            assertThat(http.exchange("/api/v1/social/guild/challenges/" + other + "/cancel", HttpMethod.POST,
                    new HttpEntity<>(headers(b.members.get(0))), String.class).getStatusCodeValue()).isEqualTo(200);
            JsonNode cancelled = a.lead().next("notify").get("d");
            assertThat(cancelled.get("kind").asText()).as("taken back").isEqualTo("GUILD_CHALLENGE_CANCELLED");
            assertThat(cancelled.at("/data/challengeId").asLong()).isEqualTo(other);
        } finally {
            guildWar(false);
        }
    }

    @Test
    void fourSquadsInTheClashQueueGetOneGuildClashRoom() throws Exception {
        List<WarGuild> four = new ArrayList<>();
        for (String tag : new String[] {"CA", "CB", "CC", "CD"}) {
            WarGuild g = warGuild(tag);
            readySquad(g);
            four.add(g);
        }
        Client first = four.get(0).lead();
        first.send("{\"t\":\"squad.queue\",\"rid\":10,\"d\":{\"mode\":\"GUILD_CLASH\"}}");
        assertThat(first.next("error").at("/d/code").asText()).as("the clash is off").isEqualTo("PLAY_MODE_CLOSED");
        guildMode("GUILD_CLASH", true);
        try {
            first.send("{\"t\":\"squad.queue\",\"rid\":11,\"d\":{\"mode\":\"TEAMS4\"}}");
            assertThat(first.next("error").at("/d/code").asText()).isEqualTo("VALIDATION_FAILED");
            for (int i = 3; i >= 0; i--) { // the last opened queues first
                four.get(i).lead().send("{\"t\":\"squad.queue\",\"rid\":12,\"d\":{\"mode\":\"GUILD_CLASH\"}}");
                four.get(i).lead().next("ok");
                clock.goForward(Duration.ofSeconds(1));
            }
            assertThat(squadIn(four.get(0).phones.get(1), "QUEUED", 5).get("mode").asText()).isEqualTo("GUILD_CLASH");
            JsonNode list = json.readTree(http.exchange("/api/v1/admin/lobby/squads", HttpMethod.GET, new HttpEntity<>(adminHeaders()),
                    String.class).getBody());
            assertThat(list.findValues("mode").stream().map(JsonNode::asText)).contains("GUILD_CLASH");

            service.tick();
            for (WarGuild g : four) {
                for (Client phone : g.phones) {
                    assertThat(phone.next("match.found").at("/d/mode").asText()).isEqualTo("GUILD_CLASH");
                }
            }
            NodeApi.Lineup lineup = nodes.node(1).lineups.get(nodes.node(1).lineups.size() - 1);
            assertThat(lineup.isFriendly()).isFalse();
            assertThat(lineup.getSides()).extracting(NodeApi.Side::getGuildId).as("in the order of their wait")
                    .containsExactly(four.get(3).guildId, four.get(2).guildId, four.get(1).guildId, four.get(0).guildId);
            JsonNode playing = squadIn(four.get(3).phones.get(4), "PLAYING", 5);
            assertThat(playing.get("mode").asText()).isEqualTo("GUILD_CLASH");
            long guildMatchId = playing.get("guildMatchId").asLong();
            assertThat(guildMatchId).isEqualTo(lineup.getGuildMatchId());
            assertThat(count("guild_match WHERE id = ? AND kind = 'CLASH' AND NOT rated AND paid", guildMatchId)).isEqualTo(1);

            assertThat(admin("/api/v1/admin/lobby/guild-matches/" + guildMatchId + "/void", "{\"reason\":\"a test\"}")
                    .getStatusCodeValue()).isEqualTo(200);
            JsonNode again = squadIn(four.get(2).lead(), "FORMING", 1);
            assertThat(again.get("mode").isNull()).as("no mode while it forms").isTrue();
        } finally {
            guildMode("GUILD_CLASH", false);
        }
    }

    /** A guild of the squad tests: a leader and four members, all members since long ago, each with an open socket. */
    private static final class WarGuild {
        final long guildId;
        final List<Long> members;
        final List<Client> phones;

        WarGuild(long guildId, List<Long> members, List<Client> phones) {
            this.guildId = guildId;
            this.members = members;
            this.phones = phones;
        }

        Client lead() {
            return phones.get(0);
        }
    }

    private void guildWar(boolean on) {
        guildMode("GUILD_WAR", on);
    }

    /** The mode's switch, and node 1 plays it. */
    private void guildMode(String mode, boolean on) {
        db.update("UPDATE setting SET value = ? WHERE name = ?", on ? "1" : "0", "mode." + mode + ".enabled");
        settings.readAgain();
        nodes.node(1).playable.remove(mode);
        if (on) {
            nodes.node(1).playable.add(mode);
        }
        gameNodes.pollAll();
    }

    private WarGuild warGuild(String tag) throws Exception {
        long leader = player();
        db.update("UPDATE player_card SET level = 10 WHERE account_id = ?", leader);
        long guildId = guildCreation.create(leader, "War " + tag, tag, JoinPolicy.OPEN).getGuild().getGuildId();
        List<Long> members = new ArrayList<>(Collections.singletonList(leader));
        for (int i = 0; i < 4; i++) {
            long member = player();
            guildJoins.join(member, guildId);
            members.add(member);
        }
        db.update("UPDATE guild_member SET joined_at = '2026-01-01 00:00:00' WHERE guild_id = ?", guildId);
        directory.refresh(guildId, Collections.<Long>emptyList());
        List<Client> phones = new ArrayList<>();
        for (Long member : members) {
            Client phone = open(member);
            phone.next("hello");
            phones.add(phone);
        }
        return new WarGuild(guildId, members, phones);
    }

    /** The leader opens a squad of 5; the others join and are ready. @return the squad id */
    private static long readySquad(WarGuild guild) throws Exception {
        guild.lead().send("{\"t\":\"squad.open\",\"rid\":1,\"d\":{\"size\":5}}");
        guild.lead().next("ok");
        for (int i = 1; i < 5; i++) {
            Client phone = guild.phones.get(i);
            phone.send("{\"t\":\"squad.join\",\"rid\":2}");
            phone.next("ok");
            phone.send("{\"t\":\"squad.ready\",\"rid\":3,\"d\":{\"ready\":true}}");
            phone.next("ok");
        }
        return squadIn(guild.lead(), "FORMING", 5).get("squadId").asLong();
    }

    /** A running tournament of the two guilds, a bracket of 2 (the final): a with 4 players on its roster, b with 5. */
    private long tournament(Instant starts, WarGuild a, WarGuild b) {
        String now = utc(clock.instant());
        db.update("INSERT INTO contest (type, name, rules, prizes, stat_policy, max_guilds, starts_at, ends_at, status, created_at,"
                + " published_at) VALUES ('TOURNAMENT', '{\"en\": \"Cup\"}', '{\"playersPerSide\": 5, \"ruleSet\": \"KILLS\","
                + " \"statPolicy\": \"EQUAL\"}', '{\"places\": [100]}', 'EQUAL', 8, ?, ?, 'RUNNING', ?, ?)", utc(starts),
                utc(starts.plus(Duration.ofHours(1))), now, now);
        long id = db.queryForObject("SELECT MAX(id) FROM contest", Long.class);
        for (WarGuild g : Arrays.asList(a, b)) {
            db.update("INSERT INTO contest_entry (contest_id, guild_id, status, seed, registered_at) VALUES (?, ?, 'ACTIVE', ?, ?)", id,
                    g.guildId, g == a ? 1 : 2, now);
            for (Long member : g == a ? g.members.subList(0, 4) : g.members) {
                db.update("INSERT INTO contest_roster (contest_id, account_id, guild_id) VALUES (?, ?, ?)", id, member, g.guildId);
            }
        }
        db.update("INSERT INTO contest_bracket (contest_id, round, slot, guild_a, guild_b, starts_at) VALUES (?, 1, 0, ?, ?, ?)", id,
                a.guildId, b.guildId, utc(starts));
        return id;
    }

    /** The next squad push of a tournament squad. */
    private static JsonNode tournamentSquad(Client client) throws InterruptedException {
        while (true) {
            JsonNode squad = client.next("squad").get("d");
            if (!squad.get("tournament").isNull()) {
                return squad;
            }
        }
    }

    private static String utc(Instant moment) {
        return moment.toString().replace('T', ' ').replace("Z", "");
    }

    /** The next squad push with this state and this many members ready. */
    private static JsonNode squadIn(Client client, String state, int ready) throws InterruptedException {
        while (true) {
            JsonNode squad = client.next("squad").get("d");
            int count = 0;
            for (JsonNode member : squad.get("members")) {
                count += member.get("ready").asBoolean() ? 1 : 0;
            }
            if (squad.get("state").asText().equals(state) && count == ready) {
                return squad;
            }
        }
    }

    private static JsonNode partyOf(Client client, int size) throws InterruptedException {
        while (true) {
            JsonNode party = client.next("party").get("d");
            if (party.get("members").size() == size) {
                return party;
            }
        }
    }

    /** The server closes the row last, after the presence. */
    private void awaitClosedRow(long account) throws InterruptedException {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (count("presence_session WHERE account_id = ? AND disconnected_at IS NULL", account) > 0) {
            assertThat(System.nanoTime()).as("the server has not closed the row of " + account).isLessThan(until);
            Thread.sleep(10);
        }
    }

    /** Every frame that comes before the answer to a ping: what the server sent so far. */
    private static List<JsonNode> untilPong(Client client) throws Exception {
        client.send("{\"t\":\"ping\"}");
        List<JsonNode> frames = new ArrayList<>();
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < end) {
            JsonNode frame = client.frames.poll(100, TimeUnit.MILLISECONDS);
            if (frame != null && frame.path("t").asText().equals("pong")) {
                return frames;
            }
            if (frame != null) {
                frames.add(frame);
            }
        }
        throw new AssertionError("No pong within 5 s");
    }

    private static void ping(Client client) throws Exception {
        client.send("{\"t\":\"ping\"}");
        client.next("pong");
    }

    private long player() {
        long account = NEXT_ACCOUNT.incrementAndGet();
        db.update("INSERT INTO player_card (account_id, nickname, tag, profile_version) VALUES (?, ?, 42, 1)", account, "P" + account);
        return account;
    }

    private String token(long account) {
        return token(account, Duration.ofMinutes(30));
    }

    private String token(long account, Duration valid) {
        return "t." + account + "." + clock.instant().plus(valid).getEpochSecond();
    }

    private Client open(long account) throws Exception {
        return connect("/ws/lobby?game_data=1&client=1.0.3&access_token=" + token(account));
    }

    private Client connect(String path) throws Exception {
        Client client = new Client();
        client.session = new StandardWebSocketClient().doHandshake(client, "ws://localhost:" + port + path).get(5, TimeUnit.SECONDS);
        clients.add(client);
        return client;
    }

    private ResponseEntity<String> admin(String path, String body) {
        HttpHeaders headers = adminHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return http.postForEntity(path, new HttpEntity<>(body, headers), String.class);
    }

    private HttpHeaders adminHeaders() {
        return headers(ADMIN);
    }

    private HttpHeaders headers(long account) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token(account));
        return headers;
    }

    private int count(String sql, Object... values) {
        return db.queryForObject("SELECT COUNT(*) FROM " + sql, Integer.class, values);
    }

    /** A phone: the frames it got, and how its socket closed. */
    private final class Client extends TextWebSocketHandler {

        private final BlockingQueue<JsonNode> frames = new LinkedBlockingQueue<>();
        private final CompletableFuture<CloseStatus> closed = new CompletableFuture<>();
        private WebSocketSession session;

        @Override
        protected void handleTextMessage(WebSocketSession s, TextMessage message) throws Exception {
            frames.add(json.readTree(message.getPayload()));
        }

        @Override
        public void afterConnectionClosed(WebSocketSession s, CloseStatus status) {
            closed.complete(status);
        }

        void send(String text) throws Exception {
            session.sendMessage(new TextMessage(text));
        }

        /** The next frame of this type; frames of other types before it are dropped. */
        JsonNode next(String type) throws InterruptedException {
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (System.nanoTime() < end) {
                JsonNode frame = frames.poll(100, TimeUnit.MILLISECONDS);
                if (frame != null && frame.path("t").asText().equals(type)) {
                    return frame;
                }
            }
            throw new AssertionError("No frame " + type + " within 5 s");
        }

        List<JsonNode> pending() {
            List<JsonNode> result = new ArrayList<>();
            frames.drainTo(result);
            return result;
        }
    }
}
