package io.tanio.lobby.game.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.game.data.RuleSet;
import io.tanio.lobby.StubHttp;
import io.tanio.lobby.game.application.GameNode;
import io.tanio.lobby.game.application.GameNodeSettings;
import io.tanio.lobby.game.application.NodeApi;
import io.tanio.lobby.game.application.NodeCallException;
import io.tanio.lobby.game.application.NodeStatus;
import io.tanio.lobby.game.application.Session;
import io.tanio.lobby.game.application.Switches;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

/** The internal API of a game-server as the lobby calls it, against a stub that answers like the game-server does. */
class HttpNodeApiTest {

    private static final String STATUS = "{'node': 1, 'state': 'OPEN', 'drainEndsAt': null, 'gameDataVersion': 3, 'players': 5, 'bots': 7,"
            + " 'maxRooms': 72, 'ioDelayMs': 3.5, 'playable': ['FFA'], 'rooms': [{'id': '1-1', 'mode': 'FFA', 'humans': 5, 'bots': 7, 'held': 1, 'avgLevel': 22,"
            + " 'tickP99Ms': 1.5}], 'workers': [{'number': 1, 'rooms': 1, 'tanks': 12, 'tickP99Ms': 1.5}],"
            + " 'spool': {'files': 0, 'oldest': null}, 'switches': {'modes': ['FFA'], 'botsEnabled': true, 'botsFillTo': 8}}";

    private StubHttp stub;
    private NodeApi api;
    private GameNode node;

    @BeforeEach
    void start() throws Exception {
        stub = new StubHttp();
        node = new GameNode(1, stub.url());
        GameNodeSettings settings = new GameNodeSettings();
        settings.setPollTimeout(Duration.ofMillis(300));
        settings.setReserveTimeout(Duration.ofMillis(1500));
        ObjectMapper json = Jackson2ObjectMapperBuilder.json().build(); // as Spring makes it: unknown fields are skipped
        api = new HttpNodeApi(new RestTemplateBuilder(), settings, json, "test-token");
    }

    @AfterEach
    void stop() {
        stub.close();
    }

    @Test
    void theStatusAsReadAndAsItCame() {
        stub.answer("GET", "/internal/status", 200, STATUS);
        NodeApi.StatusReply reply = api.status(node);
        NodeStatus status = reply.getStatus();
        assertThat(status.getGameDataVersion()).isEqualTo(3);
        assertThat(status.isOpen()).isTrue();
        assertThat(status.canPlay("FFA")).isTrue();
        assertThat(status.getMaxRooms()).as("a renamed field would read as 0: 'may open rooms'").isEqualTo(72);
        assertThat(status.getIoDelayMs()).isEqualTo(3.5);
        assertThat(status.getRooms().get(0).getHeld()).isEqualTo(1);
        assertThat(status.getWorkers().get(0).getTickP99Ms()).isEqualTo(1.5);
        assertThat(status.getSwitches()).isEqualTo(new Switches(Arrays.asList("FFA"), true, 8));
        assertThat(reply.getRaw().path("spool").path("files").asInt()).as("for the admin, every field").isZero();
        StubHttp.Call call = stub.calls.get(0);
        assertThat(call.getToken()).isEqualTo("test-token");
        assertThat(call.getRequestId()).as("outside a request").isNull();
    }

    @Test
    void sessions() {
        stub.answer("GET", "/internal/sessions", 200, "{'sessions': [{'accountId': 5, 'roomId': '1-1', 'mode': 'FFA', 'connected': false}]}");
        List<Session> sessions = api.sessions(node);
        assertThat(sessions).containsExactly(new Session(5, "1-1", "FFA", false));
    }

    @Test
    void aSeatIsHeldOrRefusedWithItsCode() throws Exception {
        stub.answer("POST", "/internal/reservations", 200, "{'roomId': '1-7', 'expiresAt': '2026-12-22T12:00:30Z'}");
        NodeApi.Reservation held = api.reserve(node, "FFA", null, 5);
        assertThat(held.isHeld()).isTrue();
        assertThat(held.getRoomId()).isEqualTo("1-7");
        assertThat(held.getExpiresAt()).isEqualTo(Instant.parse("2026-12-22T12:00:30Z"));
        assertThat(new ObjectMapper().readTree(stub.calls.get(0).getBody()).toString())
                .isEqualTo("{\"mode\":\"FFA\",\"roomId\":null,\"accountIds\":[5]}");

        stub.answer("POST", "/internal/reservations", 409, "{'error': {'code': 'ROOM_FULL', 'message': 'full'}}");
        assertThat(api.reserve(node, "FFA", "1-7", 5).getRefusal()).isEqualTo("ROOM_FULL");
        stub.answer("POST", "/internal/reservations", 503, "{'error': {'code': 'ROOM_BUSY', 'message': 'late'}}");
        assertThat(api.reserve(node, "FFA", "1-7", 5).getRefusal()).isEqualTo("ROOM_BUSY");
    }

    @Test
    void aGuildMatchRoomGetsItsLineupWithTheRuleSet() throws Exception {
        stub.answer("POST", "/internal/reservations", 200, "{'roomId': '1-8', 'expiresAt': '2026-12-22T12:00:30Z'}");
        NodeApi.Lineup lineup = new NodeApi.Lineup(7, true, RuleSet.DOMINATION, Arrays.asList(
                new NodeApi.Side(1, 11, Arrays.asList(1L, 2L)), new NodeApi.Side(2, 12, Arrays.asList(3L, 4L))));
        assertThat(api.reserve(node, "GUILD_WAR", lineup).getRoomId()).isEqualTo("1-8");
        JsonNode body = new ObjectMapper().readTree(stub.calls.get(0).getBody());
        assertThat(body.get("mode").asText()).isEqualTo("GUILD_WAR");
        assertThat(body.get("lineup").toString()).as("as the game-server reads it (D174, D183)").isEqualTo("{\"guildMatchId\":7,"
                + "\"friendly\":true,\"ruleSet\":\"DOMINATION\",\"sides\":[{\"team\":1,\"guildId\":11,\"accountIds\":[1,2]},"
                + "{\"team\":2,\"guildId\":12,\"accountIds\":[3,4]}]}");
    }

    @Test
    void anythingElseIsAFailedCall() {
        stub.answer("POST", "/internal/reservations", 500, "{'error': {'code': 'INTERNAL'}}");
        assertThatThrownBy(() -> api.reserve(node, "FFA", null, 5)).isInstanceOf(NodeCallException.class).hasMessageContaining("500");
        stub.answer("POST", "/internal/reservations", 409, "{}");
        assertThatThrownBy(() -> api.reserve(node, "FFA", null, 5)).as("no code").isInstanceOf(NodeCallException.class);
        stub.answer("POST", "/internal/reservations", 200, "{'expiresAt': '2026-12-22T12:00:30Z'}");
        assertThatThrownBy(() -> api.reserve(node, "FFA", null, 5)).as("no room").isInstanceOf(NodeCallException.class);
        stub.answer("POST", "/internal/reservations", 200, "{'roomId': '1-7', 'expiresAt': 'soon'}");
        assertThatThrownBy(() -> api.reserve(node, "FFA", null, 5)).as("no time").isInstanceOf(NodeCallException.class);
        stub.answer("GET", "/internal/status", 200, "<html>proxy error</html>");
        assertThatThrownBy(() -> api.status(node)).isInstanceOf(NodeCallException.class).hasMessageContaining("no JSON");
        stub.answer("GET", "/internal/status", 401, "{'error': {'code': 'AUTH_REQUIRED'}}");
        assertThatThrownBy(() -> api.status(node)).isInstanceOf(NodeCallException.class).hasMessageContaining("401");
    }

    @Test
    void aSlowNodeFailsTheQuickCallsButNotAReservation() {
        stub.answer("GET", "/internal/status", 200, STATUS, 800);
        assertThatThrownBy(() -> api.status(node)).isInstanceOf(NodeCallException.class);
        stub.answer("POST", "/internal/reservations", 200, "{'roomId': '1-7', 'expiresAt': '2026-12-22T12:00:30Z'}", 800);
        assertThat(api.reserve(node, "FFA", "1-7", 5).isHeld()).as("a reservation waits for the tick of the room").isTrue();
    }

    @Test
    void aNodeThatIsntThere() throws Exception {
        GameNode gone = new GameNode(2, StubHttp.nobodyListens());
        assertThatThrownBy(() -> api.status(gone)).isInstanceOf(NodeCallException.class);
        assertThatThrownBy(() -> api.reserve(gone, "FFA", null, 5)).isInstanceOf(NodeCallException.class);
    }

    @Test
    void switchesAndKick() throws Exception {
        stub.answer("PUT", "/internal/switches", 200, "{'modes': ['FFA'], 'botsEnabled': false, 'botsFillTo': 8}");
        api.sendSwitches(node, new Switches(Arrays.asList("FFA"), false, 8));
        assertThat(new ObjectMapper().readTree(stub.calls.get(0).getBody()).toString())
                .isEqualTo("{\"modes\":[\"FFA\"],\"botsEnabled\":false,\"botsFillTo\":8}");

        stub.answer("POST", "/internal/kick", 200, "{'found': true}");
        assertThat(api.kick(node, 5, "BANNED")).isTrue();
        assertThat(new ObjectMapper().readTree(stub.calls.get(1).getBody()).toString()).isEqualTo("{\"accountId\":5,\"reason\":\"BANNED\"}");
        stub.answer("POST", "/internal/kick", 200, "{'found': false}");
        assertThat(api.kick(node, 5, "BANNED")).isFalse();
    }
}
