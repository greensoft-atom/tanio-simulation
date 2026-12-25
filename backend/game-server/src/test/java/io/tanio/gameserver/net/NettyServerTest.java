package io.tanio.gameserver.net;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.game.data.Mode;
import io.tanio.game.data.Stats;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.ServerMessage;
import io.tanio.game.ticket.JoinTicket;
import io.tanio.game.ticket.TicketCodec;
import io.tanio.gameserver.api.InternalApi;
import io.tanio.gameserver.config.GameJson;
import io.tanio.gameserver.result.ResultSender;
import io.tanio.gameserver.result.ResultSpool;
import io.tanio.gameserver.room.NodeSettings;
import io.tanio.gameserver.room.RoomManager;
import io.tanio.gameserver.sim.SimKit;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A real server on a free port with running room workers, and real WebSocket and HTTP clients (realtime-and-rooms.md §12). */
class NettyServerTest {

    private static final String SECRET = "the-ticket-secret-of-the-tests-0123456789";
    private static final String TOKEN = "the-internal-token-of-the-tests-0123456789";
    private static final ObjectMapper JSON = GameJson.create();

    @TempDir
    Path spoolDir;

    private final TicketCodec codec = new TicketCodec(SECRET);
    private RoomManager rooms;
    private NettyServer server;
    private ScheduledExecutorService timer;

    @BeforeEach
    void start() throws Exception {
        rooms = new RoomManager(NodeSettings.builder().node(1).workers(2).maxRooms(4).drainMinutes(15).protocolMinVersion(1)
                .slowTickNanos(Long.MAX_VALUE).build(), SimKit.DATA, codec, Clock.systemUTC(), r -> { });
        rooms.start();
        timer = Executors.newSingleThreadScheduledExecutor();
        ResultSender none = body -> new ResultSender.Answer(0, 0, Collections.emptyList());
        ResultSpool spool = new ResultSpool(spoolDir, none, JSON, Clock.systemUTC());
        spool.open();
        IoDelay ioDelay = new IoDelay();
        server = new NettyServer(
                "127.0.0.1", 0, 1, true, rooms, new InternalApi(rooms, spool, JSON, timer, ioDelay::millis, 15), ioDelay, TOKEN);
        server.start();
    }

    @AfterEach
    void stop() throws InterruptedException {
        server.stop(1000);
        rooms.shutdown(1000);
        timer.shutdownNow();
    }

    @Test
    void aPlayerJoinsGetsTheWelcomeAndTicksAndLeaves() throws Exception {
        String roomId = reserve(42);
        try (TestSocket socket = new TestSocket(server.port(), "/ws/game/1")) {
            socket.send(new ClientMessage.Hello(Protocol.VERSION, codec.sign(ticket(42, roomId)), "test"));

            List<ServerMessage> welcome = socket.next(2000);
            assertThat(welcome).isNotNull();
            assertThat(welcome.get(0)).isInstanceOf(RoomMessages.Welcome.class);
            List<ServerMessage> tick = socket.next(2000);
            assertThat(tick.get(0)).isInstanceOf(RoomMessages.Tick.class);

            socket.send(new ClientMessage.Input(0, 0, 0, 0, 0, 0), new ClientMessage.Ping(77));
            boolean pong = false;
            for (int i = 0; i < 20 && !pong; i++) {
                pong = socket.next(1000).contains(new RoomMessages.Pong(77));
            }
            assertThat(pong).isTrue();

            socket.send(new ClientMessage.Leave());
            assertThat(socket.closeStatus(2000)).isEqualTo(Codes.CLOSE_LEAVE);
        }
    }

    @Test
    void aWrongTicketIsRefusedAndClosedWithItsStatus() throws Exception {
        try (TestSocket socket = new TestSocket(server.port(), "/ws/game/1")) {
            socket.send(new ClientMessage.Hello(Protocol.VERSION, "not.a.ticket", "test"));

            List<ServerMessage> answer = socket.next(2000);
            assertThat(answer.get(0)).isInstanceOf(RoomMessages.Refused.class);
            assertThat(((RoomMessages.Refused) answer.get(0)).getCode()).isEqualTo(Codes.Refuse.TICKET_INVALID.code());
            assertThat(socket.closeStatus(2000)).isEqualTo(Codes.Refuse.TICKET_INVALID.closeStatus());
        }
    }

    @Test
    void afterItsCloseFrameTheServerWaitsForTheClient() throws Exception {
        try (TestSocket socket = new TestSocket(server.port(), "/ws/game/1", false)) {
            socket.send(new ClientMessage.Hello(Protocol.VERSION, "not.a.ticket", "test"));
            assertThat(socket.closeStatus(2000)).isEqualTo(Codes.Refuse.TICKET_INVALID.closeStatus());
            socket.send(new ClientMessage.Ping(1)); // still on the way when the Close frame came
            Thread.sleep(300);
            assertThat(socket.isOpen()).as("no close at once: it would answer the ping with a TCP reset").isTrue();
            assertThat(socket.goneWithin(Session.CLOSE_WAIT_MILLIS + 2000)).as("a client that never closes is closed").isTrue();
        }
    }

    @Test
    void theFirstMessageMustBeHello() throws Exception {
        try (TestSocket socket = new TestSocket(server.port(), "/ws/game/1")) {
            socket.send(new ClientMessage.Ping(1));
            assertThat(socket.closeStatus(2000)).isEqualTo(Codes.Kick.PROTOCOL_ERROR.closeStatus());
        }
    }

    @Test
    void textFramesAndBigPacketsEndTheConnection() throws Exception {
        String roomId = reserve(42, 43);
        try (TestSocket socket = new TestSocket(server.port(), "/ws/game/1")) {
            socket.sendText("hello");
            assertThat(socket.closeStatus(2000)).isEqualTo(Codes.Kick.PROTOCOL_ERROR.closeStatus());
        }
        try (TestSocket socket = new TestSocket(server.port(), "/ws/game/1")) {
            socket.send(new ClientMessage.Hello(Protocol.VERSION, codec.sign(ticket(43, roomId)), "test"));
            assertThat(socket.next(2000)).isNotNull();
            socket.sendBytes(new byte[Protocol.MAX_PACKET + 1]);
            assertThat(socket.closeStatus(2000)).as("later packets: at most 1 KB").isEqualTo(Codes.Kick.PROTOCOL_ERROR.closeStatus());
        }
        try (TestSocket socket = new TestSocket(server.port(), "/ws/game/1")) {
            socket.sendBytes(new byte[Protocol.MAX_FIRST_PACKET + 1]);
            assertThat(socket.closeStatus(2000)).as("a frame above 4 KB: the WebSocket status 1009").isEqualTo(1009);
        }
    }

    @Test
    void theInternalApiNeedsTheToken() throws Exception {
        assertThat(http("GET", "/internal/status", null, null).status).isEqualTo(401);
        assertThat(http("GET", "/internal/status", "wrong", null).status).isEqualTo(401);

        Answer status = http("GET", "/internal/status", TOKEN, null);
        assertThat(status.status).isEqualTo(200);
        assertThat(status.json.get("node").asInt()).isEqualTo(1);
        assertThat(status.json.get("state").asText()).isEqualTo("OPEN");
        assertThat(http("GET", "/internal/health", TOKEN, null).json.get("status").asText()).isEqualTo("UP");
        assertThat(http("GET", "/", null, null).status).isEqualTo(404);

        Answer bad = http("POST", "/internal/reservations", TOKEN, "{\"mode\":\"FFA\",\"accountIds\":[]}");
        assertThat(bad.status).isEqualTo(400);
        assertThat(bad.json.at("/error/code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(bad.json.at("/error/requestId").asText()).isNotEmpty();
    }

    // ---------------------------------------------------------------- helpers

    private String reserve(long... accounts) throws IOException {
        StringBuilder ids = new StringBuilder();
        for (long a : accounts) {
            ids.append(ids.length() == 0 ? "" : ",").append(a);
        }
        Answer answer = http("POST", "/internal/reservations", TOKEN, "{\"mode\":\"FFA\",\"accountIds\":[" + ids + "]}");
        assertThat(answer.status).as(answer.json.toString()).isEqualTo(200);
        return answer.json.get("roomId").asText();
    }

    private static JoinTicket ticket(long account, String roomId) {
        Instant now = Instant.now();
        return JoinTicket.builder().id(UUID.randomUUID().toString()).accountId(account).issuedAt(now).expiresAt(now.plus(JoinTicket.LIFETIME))
                .node(1).roomId(roomId).mode(Mode.FFA).nickname("p" + account).tag(1).level(1).vipLevel(0).stars(0)
                .bonusPct(Stats.of(0, 0, 0, 0, 0, 0, 0, 0)).classMask(SimKit.ALL_CLASSES).look(new JoinTicket.Look("", "", "")).build();
    }

    private static final class Answer {
        int status;
        JsonNode json;
    }

    private Answer http(String method, String path, String token, String body) throws IOException {
        HttpURLConnection http = (HttpURLConnection) new URL("http://127.0.0.1:" + server.port() + path).openConnection();
        http.setRequestMethod(method);
        if (token != null) {
            http.setRequestProperty(InternalHttpHandler.TOKEN_HEADER, token);
        }
        if (body != null) {
            http.setDoOutput(true);
            http.setRequestProperty("Content-Type", "application/json");
            try (OutputStream out = http.getOutputStream()) {
                out.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        Answer answer = new Answer();
        answer.status = http.getResponseCode();
        try (InputStream in = answer.status < 400 ? http.getInputStream() : http.getErrorStream()) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            while (in != null && (n = in.read(buffer)) > 0) {
                bytes.write(buffer, 0, n);
            }
            answer.json = JSON.readTree(bytes.toByteArray().length == 0 ? "{}".getBytes(StandardCharsets.UTF_8)
                    : bytes.toByteArray());
        }
        http.disconnect();
        return answer;
    }
}
