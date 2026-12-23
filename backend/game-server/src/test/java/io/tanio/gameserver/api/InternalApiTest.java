package io.tanio.gameserver.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.result.LifeResult;
import io.tanio.gameserver.config.GameJson;
import io.tanio.gameserver.result.ResultSender;
import io.tanio.gameserver.result.ResultSpool;
import io.tanio.gameserver.room.FakeConnection;
import io.tanio.gameserver.room.RoomKit;
import io.tanio.gameserver.room.RoomManager;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Collections;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The endpoints of /internal/** without the network (realtime-and-rooms.md §10). */
class InternalApiTest {

    private static final ObjectMapper JSON = GameJson.create();

    @TempDir
    Path spoolDir;

    private final RoomKit kit = new RoomKit();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
    private InternalApi api;

    @BeforeEach
    void create() {
        ResultSender none = body -> new ResultSender.Answer(0, 0, Collections.emptyList());
        ResultSpool spool = new ResultSpool(spoolDir, none, JSON, kit.clock);
        spool.open();
        api = new InternalApi(kit.manager, spool, JSON, timer, () -> 0.0, 15);
    }

    @AfterEach
    void stop() {
        timer.shutdownNow();
    }

    @Test
    void aReservationMakesARoomAndAnswersWithItsId() throws IOException {
        CompletableFuture<ApiResponse> answer = api.handle("POST", "/internal/reservations",
                body("{\"mode\":\"FFA\",\"accountIds\":[42,42,43]}"), "r1");
        kit.ticks(1);

        JsonNode json = json(answer.join());
        assertThat(answer.join().getStatus()).isEqualTo(200);
        assertThat(json.get("roomId").asText()).isEqualTo("1-1");
        assertThat(json.get("expiresAt").asText()).isEqualTo(kit.clock.instant().plus(Duration.ofSeconds(30)).toString());
    }

    @Test
    void aReservationOf2TeamsAnswersWithTheTeamAndTheStatusCountsEachTeam() throws IOException {
        CompletableFuture<ApiResponse> teams = api.handle("POST", "/internal/reservations",
                body("{\"mode\":\"TEAMS2\",\"accountIds\":[42,43]}"), "t1");
        CompletableFuture<ApiResponse> ffa = api.handle("POST", "/internal/reservations", body("{\"mode\":\"FFA\",\"accountIds\":[44]}"),
                "t2");
        kit.ticks(1);
        kit.seconds(1);

        assertThat(json(teams.join()).get("team").asInt()).isEqualTo(1);
        assertThat(json(ffa.join()).has("team")).as("no team without teams").isFalse();
        JsonNode rooms = json(api.handle("GET", "/internal/status", new byte[0], "t3").join()).get("rooms");
        assertThat(rooms).hasSize(2);
        for (JsonNode room : rooms) {
            if (room.get("mode").asText().equals("TEAMS2")) {
                assertThat(room.get("teams").toString())
                        .isEqualTo("[{\"team\":1,\"humans\":0,\"bots\":0,\"held\":2},{\"team\":2,\"humans\":0,\"bots\":0,\"held\":0}]");
            } else {
                assertThat(room.has("teams")).isFalse();
            }
        }
    }

    @Test
    void wrongRequestsGetTheErrorFormat() throws IOException {
        assertError(api.handle("POST", "/internal/reservations", body("{\"mode\":\"SOCCER\",\"accountIds\":[1]}"), "r2"), 400,
                "VALIDATION_FAILED");
        assertError(api.handle("POST", "/internal/reservations", body("{\"mode\":\"FFA\",\"accountIds\":[0]}"), "r3"), 400,
                "VALIDATION_FAILED");
        assertError(api.handle("POST", "/internal/reservations", body("{broken"), "r4"), 400, "BAD_REQUEST");
        assertError(api.handle("POST", "/internal/reservations", body("{\"mode\":\"FFA\",\"accountIds\":[1],\"withAccount\":2}"), "r4b"),
                400, "VALIDATION_FAILED");
        assertError(api.handle("GET", "/internal/reservations", new byte[0], "r5"), 405, "METHOD_NOT_ALLOWED");
        assertError(api.handle("GET", "/internal/nothing", new byte[0], "r6"), 404, "NOT_FOUND");
        assertError(api.handle("PUT", "/internal/switches", body("{\"modes\":[\"FFA\"],\"botsEnabled\":true,\"botsFillTo\":21}"), "r7"),
                400, "VALIDATION_FAILED");
        assertError(api.handle("POST", "/internal/kick", body("{\"accountId\":5,\"reason\":\"ANGRY\"}"), "r8"), 400,
                "VALIDATION_FAILED");
    }

    @Test
    void aGuildMatchRoomIsOpenedWithItsLineupAndTakesOnlyItsAccounts() throws IOException {
        String lineup = "\"lineup\":{\"guildMatchId\":77,\"friendly\":false,\"sides\":[{\"team\":2,\"guildId\":9,\"accountIds\":[3,4]},"
                + "{\"team\":1,\"guildId\":8,\"accountIds\":[1,2]}]}";
        CompletableFuture<ApiResponse> opened = api.handle("POST", "/internal/reservations",
                body("{\"mode\":\"GUILD_WAR\"," + lineup + "}"), "rg1");
        kit.ticks(1);

        assertThat(opened.join().getStatus()).isEqualTo(200);
        JsonNode json = json(opened.join());
        String roomId = json.get("roomId").asText();
        assertThat(json.has("team")).as("both sides").isFalse();
        CompletableFuture<ApiResponse> again = api.handle("POST", "/internal/reservations",
                body("{\"mode\":\"GUILD_WAR\",\"roomId\":\"" + roomId + "\",\"accountIds\":[4]}"), "rg2");
        CompletableFuture<ApiResponse> stranger = api.handle("POST", "/internal/reservations",
                body("{\"mode\":\"GUILD_WAR\",\"roomId\":\"" + roomId + "\",\"accountIds\":[2,5]}"), "rg3");
        kit.ticks(1);
        assertThat(json(again.join()).get("team").asInt()).as("a new ticket for a starter: its side").isEqualTo(2);
        assertError(stranger, 409, "NOT_LISTED");

        String[] wrong = {
            "{\"mode\":\"GUILD_WAR\",\"accountIds\":[1]}",
            "{\"mode\":\"TEAMS2\"," + lineup + "}",
            "{\"mode\":\"GUILD_WAR\",\"roomId\":\"" + roomId + "\"," + lineup + "}",
            "{\"mode\":\"GUILD_WAR\",\"accountIds\":[1]," + lineup + "}",
            "{\"mode\":\"GUILD_WAR\",\"lineup\":{\"guildMatchId\":77,\"sides\":[]}}",
            "{\"mode\":\"GUILD_WAR\",\"lineup\":{\"guildMatchId\":77,\"friendly\":true,\"sides\":[{\"team\":1,\"guildId\":8,"
                + "\"accountIds\":[1]}]}}",
            lineup.replace("\"guildId\":9", "\"guildId\":8").replace("\"lineup\"", "{\"mode\":\"GUILD_WAR\",\"lineup\"") + "}",
            lineup.replace("[3,4]", "[3,1]").replace("\"lineup\"", "{\"mode\":\"GUILD_WAR\",\"lineup\"") + "}",
            lineup.replace("\"team\":2", "\"team\":1").replace("\"lineup\"", "{\"mode\":\"GUILD_WAR\",\"lineup\"") + "}",
            lineup.replace("\"team\":2", "\"team\":3").replace("\"lineup\"", "{\"mode\":\"GUILD_WAR\",\"lineup\"") + "}",
        };
        for (int i = 0; i < wrong.length; i++) {
            assertError(api.handle("POST", "/internal/reservations", body(wrong[i]), "rw" + i), 400, "VALIDATION_FAILED");
        }
        CompletableFuture<ApiResponse> tooMany = api.handle("POST", "/internal/reservations", body("{\"mode\":\"GUILD_WAR\","
                + lineup.replace("[3,4]", "[3,4,5,6,7,8,9,10,11,12,13]") + "}"), "rg4");
        assertError(tooMany, 409, "ROOM_FULL");

        String domination = "{\"mode\":\"GUILD_WAR\","
                + lineup.replace("\"friendly\":false", "\"friendly\":true,\"ruleSet\":\"DOMINATION\"").replace("[3,4]", "[13,14]")
                .replace("[1,2]", "[11,12]").replace(":77", ":78") + "}";
        CompletableFuture<ApiResponse> byDomination = api.handle("POST", "/internal/reservations", body(domination), "rg5");
        kit.ticks(1);
        assertThat(byDomination.join().getStatus()).as("the rule set of a challenge (D183): %s", json(byDomination.join())).isEqualTo(200);
        FakeConnection eleven = kit.join(11, kit.room(json(byDomination.join()).get("roomId").asText()));
        RoomMessages.ModeState state = eleven.all(RoomMessages.ModeState.class).get(0);
        assertThat(state.getDominators()).as("the room plays DOMINATION").hasSize(3);
        assertThat(state.getGoal()).as("no kills that win").isZero();
        String[] wrongRules = {domination.replace("DOMINATION", "CLASH"), domination.replace("DOMINATION", "dominate")};
        for (int i = 0; i < wrongRules.length; i++) {
            CompletableFuture<ApiResponse> answer = api.handle("POST", "/internal/reservations", body(wrongRules[i]), "rr" + i);
            assertThat(json(answer.join()).at("/error/message").asText()).contains("lineup.ruleSet: KILLS or DOMINATION in GUILD_WAR");
            assertError(answer, 400, "VALIDATION_FAILED");
        }
    }

    @Test
    void aGuildClashHasThreeOrFourSides() throws IOException {
        String three = "{\"mode\":\"GUILD_CLASH\",\"lineup\":{\"guildMatchId\":90,\"friendly\":false,\"sides\":["
                + "{\"team\":1,\"guildId\":8,\"accountIds\":[1]},{\"team\":2,\"guildId\":9,\"accountIds\":[2]},"
                + "{\"team\":4,\"guildId\":10,\"accountIds\":[3]}]}}";
        String four = three.replace("\"guildMatchId\":90", "\"guildMatchId\":91").replace("]}]}}",
                "]},{\"team\":3,\"guildId\":11,\"accountIds\":[4]}]}}").replace("[1]", "[5]").replace("[2]", "[6]")
                .replace("[3]", "[7]");
        CompletableFuture<ApiResponse> threeSides = api.handle("POST", "/internal/reservations", body(three), "rc1");
        CompletableFuture<ApiResponse> fourSides = api.handle("POST", "/internal/reservations", body(four), "rc2");
        kit.ticks(1);

        assertThat(threeSides.join().getStatus()).as("3 guilds after the wait, with team 3 left empty (D178): %s",
                json(threeSides.join())).isEqualTo(200);
        assertThat(fourSides.join().getStatus()).as("%s", json(fourSides.join())).isEqualTo(200);
        CompletableFuture<ApiResponse> byKills = api.handle("POST", "/internal/reservations",
                body(three.replace("\"friendly\":false", "\"friendly\":false,\"ruleSet\":\"KILLS\"").replace(":90", ":92")), "rc3");
        assertThat(json(byKills.join()).at("/error/message").asText()).contains("lineup.ruleSet: CLASH in GUILD_CLASH");
        String[] wrong = {
            three.replace(",{\"team\":4,\"guildId\":10,\"accountIds\":[3]}", ""),
            three.replace("\"team\":4", "\"team\":5"),
            four.replace("\"team\":3", "\"team\":1"),
        };
        for (int i = 0; i < wrong.length; i++) {
            CompletableFuture<ApiResponse> answer = api.handle("POST", "/internal/reservations", body(wrong[i]), "rcw" + i);
            assertThat(json(answer.join()).at("/error/message").asText()).as(wrong[i]).contains("lineup.sides");
            assertError(answer, 400, "VALIDATION_FAILED");
        }
    }

    @Test
    void aFullRoomAnswers409WithTheProblem() throws IOException {
        Long[] twenty = new Long[20];
        for (int i = 0; i < 20; i++) {
            twenty[i] = 100L + i;
        }
        String roomId = kit.newRoom(twenty).id();

        CompletableFuture<ApiResponse> answer = api.handle("POST", "/internal/reservations",
                body("{\"mode\":\"FFA\",\"roomId\":\"" + roomId + "\",\"accountIds\":[1]}"), "r9");
        kit.ticks(1);

        assertError(answer, 409, "ROOM_FULL");
    }

    @Test
    void switchesAreShownInTheStatus() throws IOException {
        ApiResponse put = api.handle("PUT", "/internal/switches", body("{\"modes\":[],\"botsEnabled\":false,\"botsFillTo\":0}"), "r10")
                .join();
        assertThat(put.getStatus()).isEqualTo(200);

        JsonNode status = json(api.handle("GET", "/internal/status", new byte[0], "r11").join());
        assertThat(status.at("/switches/modes")).isEmpty();
        assertThat(status.at("/switches/botsEnabled").asBoolean()).isFalse();
        assertThat(status.at("/playable").toString()).as("what the node can run, also while the switch is off")
                .isEqualTo("[\"FFA\",\"TEAMS2\",\"TEAMS4\",\"TAG\",\"MAZE\",\"DOMINATION\",\"GUILD_WAR\","
                        + "\"GUILD_CLASH\"]");
        assertThat(status.at("/maxRooms").asInt()).as("tanio.game.max-rooms of the kit: the lobby opens no room on a node that has them all")
                .isEqualTo(4);
        assertThat(status.at("/ioDelayMs").isNumber()).as("the lobby places no new players on a node whose I/O is behind").isTrue();
        assertError(api.handle("POST", "/internal/reservations", body("{\"mode\":\"FFA\",\"accountIds\":[1]}"), "r12"), 409,
                "MODE_CLOSED");
    }

    @Test
    void sessionsKickAndDrain() throws IOException {
        FakeConnection c = kit.join(42, kit.newRoom(42L));
        kit.seconds(1);

        JsonNode sessions = json(api.handle("GET", "/internal/sessions", new byte[0], "r13").join());
        assertThat(sessions.at("/sessions/0/accountId").asLong()).isEqualTo(42);
        assertThat(sessions.at("/sessions/0/connected").asBoolean()).isTrue();

        assertThat(json(api.handle("POST", "/internal/kick", body("{\"accountId\":7}"), "r14").join()).get("found").asBoolean()).isFalse();
        assertThat(json(api.handle("POST", "/internal/kick", body("{\"accountId\":42,\"reason\":\"BANNED\"}"), "r15").join())
                .get("found").asBoolean()).isTrue();
        kit.ticks(1);
        assertThat(c.closeStatus).isEqualTo(Codes.Kick.BANNED.closeStatus());
        assertThat(kit.resultsOf(42)).extracting(LifeResult::getEndReason).containsExactly("KICKED");
        assertThat(json(api.handle("POST", "/internal/kick", body("{\"accountId\":42,\"reason\":\"DUPLICATE\"}"), "r15b").join())
                .get("found").asBoolean()).as("the tank is gone already").isFalse();
        assertError(api.handle("POST", "/internal/kick", body("{\"accountId\":42,\"reason\":\"IDLE\"}"), "r15c"), 400, "VALIDATION_FAILED");

        JsonNode drain = json(api.handle("POST", "/internal/drain", new byte[0], "r16").join());
        assertThat(drain.get("state").asText()).isEqualTo("DRAINING");
        assertThat(drain.get("endsAt").asText()).isEqualTo(kit.clock.instant().plus(Duration.ofMinutes(15)).toString());
        JsonNode shorter = json(api.handle("POST", "/internal/drain", body("{\"minutes\":2}"), "r17").join());
        assertThat(shorter.get("endsAt").asText()).isEqualTo(kit.clock.instant().plus(Duration.ofMinutes(2)).toString());
        JsonNode longer = json(api.handle("POST", "/internal/drain", body("{\"minutes\":30}"), "r18").join());
        assertThat(longer.get("endsAt").asText()).as("a drain only gets shorter").isEqualTo(shorter.get("endsAt").asText());
        assertThat(kit.manager.state()).isEqualTo(RoomManager.State.DRAINING);
    }

    @Test
    void healthIsUpWhileTheWorkersRun() throws IOException {
        ApiResponse health = api.handle("GET", "/internal/health", new byte[0], "r19").join();
        assertThat(health.getStatus()).isEqualTo(200);
        assertThat(json(health).get("status").asText()).isEqualTo("UP");
    }

    private static byte[] body(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static JsonNode json(ApiResponse response) throws IOException {
        return JSON.readTree(response.getBody());
    }

    private static void assertError(CompletableFuture<ApiResponse> answer, int status, String code) throws IOException {
        assertThat(answer).isDone();
        ApiResponse response = answer.join();
        JsonNode json = json(response);
        assertThat(response.getStatus()).as(json.toString()).isEqualTo(status);
        assertThat(json.at("/error/code").asText()).isEqualTo(code);
        assertThat(json.at("/error/requestId").asText()).startsWith("r");
        assertThat(json.at("/error/message").asText()).isNotEmpty();
    }
}
