package io.tanio.lobby;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import io.tanio.common.data.Settings;
import io.tanio.lobby.game.application.GameNodes;
import io.tanio.test.Answer;
import io.tanio.test.ServiceTest;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Base of the tests of this service: requests as any player or as an admin, two game-servers in {@link FakeNodes}, player-service
 * in {@link FakeProfiles}. The nodes are asked only when a test calls {@link #poll()}.
 */
@Import({FakeNodes.class, FakeProfiles.class})
@TestPropertySource(properties = {"tanio.game.poll-every=1h",
        "tanio.game.nodes[0].id=1", "tanio.game.nodes[0].url=http://node-1.test:9101",
        "tanio.game.nodes[1].id=2", "tanio.game.nodes[1].url=http://node-2.test:9102",
        "tanio.game.ticket-secret=" + ApiTest.TICKET_SECRET})
abstract class ApiTest extends ServiceTest {

    static final long ADMIN = 999_999;
    static final String TICKET_SECRET = "a-test-secret-for-tickets-of-32-bytes";
    private static final AtomicLong NEXT_ACCOUNT = new AtomicLong(1000);

    @Autowired
    FakeNodes nodes;
    @Autowired
    FakeProfiles profiles;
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

    Answer put(long account, String path, String body) throws Exception {
        return send(HttpMethod.PUT, account, path, body);
    }

    Answer play(long account) throws Exception {
        return play(account, "FFA", 1);
    }

    Answer play(long account, String mode, int gameDataVersion) throws Exception {
        return post(account, "/play", "{'mode': '" + mode + "', 'gameDataVersion': " + gameDataVersion + "}");
    }

    /** An admin changes a number of the table setting. */
    void setting(String name, int value) throws Exception {
        Answer answer = put(ADMIN, "/admin/lobby/settings/" + name, "{'value': " + value + ", 'reason': 'only a test'}");
        if (answer.getStatus() != 200) {
            throw new IllegalStateException(answer.getBody().toString());
        }
    }

    private Answer send(HttpMethod method, long account, String path, String body, Object... values) throws Exception {
        MockHttpServletRequestBuilder request = request(method, "/api/v1" + path, values).with(jwt().jwt(t -> t.subject(String.valueOf(account)))
                .authorities(new SimpleGrantedAuthority(account == ADMIN ? "ROLE_ADMIN" : "ROLE_PLAYER")));
        return send(request, body);
    }
}
