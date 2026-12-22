package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.test.Answer;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Events of identity: a banned or deleted account leaves its game at once. */
class EventsTest extends ApiTest {

    private static final Instant NOON = Instant.parse("2026-12-22T12:00:00Z");

    @Test
    void aBannedPlayerIsKickedOnEveryNode() throws Exception {
        nodes.node(1).room("1-1", 1, 0, 20);
        nodes.node(1).session(701, "1-1", true);
        poll();
        assertThat(events(status(701, "BANNED")).getBody().get("done")).hasSize(1);
        assertThat(nodes.node(1).kicks).containsExactly("701:BANNED");
        assertThat(nodes.node(2).kicks).containsExactly("701:BANNED");

        events(status(702, "DELETED"));
        assertThat(nodes.node(1).kicks).endsWith("702:ADMIN");
        events(status(701, "ACTIVE"));
        assertThat(nodes.node(1).kicks).as("the end of a ban kicks nobody").hasSize(2);
    }

    @Test
    void ifANodeDoesntAnswerTheEventComesAgain() throws Exception {
        poll();
        nodes.node(2).down = true; // still counted as up: one failure isn't enough
        Answer answer = events(status(703, "BANNED"));
        assertThat(answer.getBody().get("done")).isEmpty();
        nodes.node(2).down = false;
        assertThat(events(status(703, "BANNED")).getBody().get("done")).hasSize(1);
    }

    private Answer events(String... events) throws Exception {
        return send(MockMvcRequestBuilders.post("/internal/events").header("X-Internal-Token", "test-token"),
                "{'events': [" + String.join(",", events) + "]}");
    }

    private static String status(long account, String status) {
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': 'AccountStatusChanged', 'aggregateId': " + account
                + ", 'occurredAt': '" + NOON + "', 'payload': {'status': '" + status + "'}}";
    }
}
