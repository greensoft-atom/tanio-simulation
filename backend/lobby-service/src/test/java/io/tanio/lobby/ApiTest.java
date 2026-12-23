package io.tanio.lobby;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import io.tanio.common.data.Settings;
import io.tanio.lobby.game.application.GameNodes;
import io.tanio.test.Answer;
import io.tanio.test.ServiceTest;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Base of the tests of this service: requests as any player or as an admin, two game-servers in {@link FakeNodes}, player-service
 * in {@link FakeProfiles} and {@link FakeGuildFees}. The nodes are asked only when a test calls {@link #poll()}.
 */
@Import({FakeNodes.class, FakeProfiles.class, FakeGuildFees.class})
@TestPropertySource(properties = {"tanio.game.poll-every=1h",
        "tanio.game.nodes[0].id=1", "tanio.game.nodes[0].url=http://node-1.test:9101",
        "tanio.game.nodes[1].id=2", "tanio.game.nodes[1].url=http://node-2.test:9102",
        "tanio.game.ticket-secret=" + ApiTest.TICKET_SECRET, "tanio.lobby.presence-every=1h",
        "tanio.lobby.contests-every=PT1H"})
abstract class ApiTest extends ServiceTest {

    static final long ADMIN = 999_999;
    static final String TICKET_SECRET = "a-test-secret-for-tickets-of-32-bytes";
    private static final AtomicLong NEXT_ACCOUNT = new AtomicLong(1000);

    @Autowired
    FakeNodes nodes;
    @Autowired
    FakeProfiles profiles;
    @Autowired
    FakeGuildFees fees;
    @Autowired
    GameNodes gameNodes;
    @Autowired
    Settings settings;

    /** Two empty nodes that are up; no tickets, holds or call limits of an earlier test. */
    @BeforeEach
    void freshNodes() {
        db.update("UPDATE setting SET value = '1' WHERE name IN ('mode.FFA.enabled', 'bots.enabled')");
        db.update("UPDATE setting SET value = '8' WHERE name = 'bots.fill-to'");
        settings.readAgain();
        nodes.reset();
        profiles.reset();
        fees.reset();
        nodes.node(1);
        nodes.node(2);
        clock.goForward(Duration.ofSeconds(41));
        poll();
    }

    long newAccount() {
        return NEXT_ACCOUNT.incrementAndGet();
    }

    /** What the timer does every second. */
    void poll() {
        gameNodes.pollAll();
    }

    Answer get(long account, String path, Object... values) throws Exception {
        return send(HttpMethod.GET, account, path, null, values);
    }

    Answer post(long account, String path, String body, Object... values) throws Exception {
        return send(HttpMethod.POST, account, path, body, values);
    }

    /** With an Idempotency-Key: payouts and corrections of a treasury. */
    Answer postOnce(long account, String key, String path, String body, Object... values) throws Exception {
        return send(authorities(request(HttpMethod.POST, "/api/v1" + path, values).header("Idempotency-Key", key), account), body);
    }

    Answer put(long account, String path, String body) throws Exception {
        return send(HttpMethod.PUT, account, path, body);
    }

    Answer patch(long account, String path, String body) throws Exception {
        return send(HttpMethod.PATCH, account, path, body);
    }

    Answer play(long account) throws Exception {
        return play(account, "FFA", 1);
    }

    Answer play(long account, String mode, int gameDataVersion) throws Exception {
        return post(account, "/play", "{'mode': '" + mode + "', 'gameDataVersion': " + gameDataVersion + "}");
    }

    /** Events to POST /internal/events, as the relay of another service sends them. */
    Answer events(String... events) throws Exception {
        return send(MockMvcRequestBuilders.post("/internal/events").header("X-Internal-Token", "test-token"),
                "{'events': [" + String.join(",", events) + "]}");
    }

    /** AccountStatusChanged of identity: ACTIVE, BANNED or DELETED. */
    static String status(long account, String status) {
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': 'AccountStatusChanged', 'aggregateId': " + account
                + ", 'occurredAt': '2026-12-22T12:00:00Z', 'payload': {'status': '" + status + "'}}";
    }

    /** ProfileChanged of player-service: the public card. */
    static String card(long account, String nickname, int tag, String status, long version) {
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': 'ProfileChanged', 'aggregateId': " + account
                + ", 'occurredAt': '2026-12-22T12:00:00Z', 'payload': {'nickname': '" + nickname + "', 'tag': " + tag
                + ", 'avatar': '', 'level': 7, 'vipLevel': 1, 'status': '" + status + "', 'profileVersion': " + version + "}}";
    }

    /** A new account whose card has arrived, with the nickname P(account) and the tag 42. */
    long player() throws Exception {
        long account = newAccount();
        assertDone(events(card(account, "P" + account, 42, "ACTIVE", 1)));
        return account;
    }

    static void assertDone(Answer answer) {
        if (answer.getStatus() != 200 || answer.getBody().get("done").size() == 0) {
            throw new IllegalStateException("Not handled: " + answer.getBody());
        }
    }

    Answer delete(long account, String path, Object... values) throws Exception {
        return send(HttpMethod.DELETE, account, path, null, values);
    }

    /** An admin changes a number of the table setting. */
    void setting(String name, int value) throws Exception {
        Answer answer = put(ADMIN, "/admin/lobby/settings/" + name, "{'value': " + value + ", 'reason': 'only a test'}");
        if (answer.getStatus() != 200) {
            throw new IllegalStateException(answer.getBody().toString());
        }
    }

    private Answer send(HttpMethod method, long account, String path, String body, Object... values) throws Exception {
        return send(authorities(request(method, "/api/v1" + path, values), account), body);
    }

    private static MockHttpServletRequestBuilder authorities(MockHttpServletRequestBuilder request, long account) {
        return request.with(jwt().jwt(t -> t.subject(String.valueOf(account)))
                .authorities(new SimpleGrantedAuthority(account == ADMIN ? "ROLE_ADMIN" : "ROLE_PLAYER")));
    }
}
