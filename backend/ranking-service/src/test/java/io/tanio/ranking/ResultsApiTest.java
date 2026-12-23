package io.tanio.ranking;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.game.result.LifeResult;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** POST /internal/results (ranking.md §3) and the own lives (§8). */
class ResultsApiTest extends ApiTest {

    @Test
    void aLifeIsStoredOnceAndGoesToPlayerService() throws Exception {
        long account = newAccount();
        LifeResult life = life(account, minutesAgo(5)).build();

        Answer first = results(life);
        assertThat(first.getStatus()).isEqualTo(200);
        assertThat(first.at("stored").asInt()).isEqualTo(1);
        Answer again = results(life, life);
        assertThat(again.at("stored").asInt()).isZero();
        assertThat(again.at("duplicates").asInt()).as("a file that is sent twice counts once").isEqualTo(2);

        assertThat(count("life_result WHERE account_id = ?", account)).isEqualTo(1);
        assertThat(count("player_stats WHERE account_id = ? AND games = 1", account)).isEqualTo(1);
        Map<String, Object> event = db.queryForMap("SELECT destination, aggregate_id, payload FROM outbox WHERE type = 'ResultRecorded'"
                + " AND event_id = UUID_TO_BIN(?)", life.getLifeId().toString());
        assertThat(event).containsEntry("destination", "player").containsEntry("aggregate_id", account);
        JsonNode payload = json.readTree(event.get("payload").toString());
        assertThat(payload.get("earned").asLong()).isEqualTo(900);
        assertThat(payload.get("gems").asInt()).isEqualTo(3);
        assertThat(payload.get("activeSeconds").asInt()).isEqualTo(240);
        assertThat(count("outbox")).as("one event per life").isEqualTo(1);
    }

    @Test
    void theItemsOfALifeAreKept() throws Exception {
        long account = newAccount();
        Map<String, Integer> items = new LinkedHashMap<>();
        items.put("MINE", 2);
        items.put("SCOPE", 1);
        played(life(account, minutesAgo(5)).itemsUsed(items).build(), life(account, minutesAgo(4)).build());

        assertThat(db.queryForList("SELECT CAST(items_used AS CHAR) FROM life_result WHERE account_id = ? ORDER BY ended_at",
                String.class, account)).containsExactly("{\"MINE\": 2, \"SCOPE\": 1}", null);
    }

    @Test
    void aLifeWithAGuildGoesToTheLobbyToo() throws Exception {
        long account = newAccount();
        LifeResult life = life(account, minutesAgo(5)).mode("TEAMS2").team(1).guildId(31L).build();

        assertThat(results(life).at("stored").asInt()).isEqualTo(1);

        assertThat(db.queryForList("SELECT destination FROM outbox WHERE event_id = UUID_TO_BIN(?) ORDER BY destination",
                String.class, life.getLifeId().toString())).containsExactly("lobby", "player");
        Map<String, Object> event = db.queryForMap("SELECT payload FROM outbox WHERE destination = 'lobby' AND event_id = UUID_TO_BIN(?)",
                life.getLifeId().toString());
        assertThat(json.readTree(event.get("payload").toString()).get("guildId").asLong()).isEqualTo(31);
        assertThat(db.queryForObject("SELECT guild_id FROM life_result WHERE account_id = ?", Long.class, account)).isEqualTo(31L);
    }

    @Test
    void aWrongResultIsRefusedAlone() throws Exception {
        long account = newAccount();
        Instant now = clock.instant();
        Answer answer = results(life(account, now.minusSeconds(60)).build(),
                life(account, now.minusSeconds(60)).score(-1L).build(),
                life(account, now.plusSeconds(120)).build(),
                life(account, now.minus(Duration.ofDays(36))).build(),
                life(account, now.minusSeconds(60)).mode("SOCCER").build(),
                life(account, now.minusSeconds(60)).endReason(null).build(),
                life(account, now.minusSeconds(60)).roomId("1-123456789012345678901234").build());

        assertThat(answer.at("stored").asInt()).isEqualTo(1);
        assertThat(answer.at("duplicates").asInt()).isZero();
        assertThat(answer.at("refused")).hasSize(6);
        assertThat(answer.text("refused.0.reason")).isEqualTo("a number is negative");
        assertThat(answer.text("refused.1.reason")).isEqualTo("endedAt is in the future");
        assertThat(answer.text("refused.2.reason")).isEqualTo("older than 35 days");
        assertThat(answer.text("refused.3.reason")).isEqualTo("unknown mode SOCCER");
        assertThat(answer.text("refused.4.reason")).isEqualTo("no endReason");
        assertThat(answer.text("refused.4.lifeId")).isNotEmpty();
        assertThat(answer.text("refused.5.reason")).isEqualTo("roomId isn't 1 to 24 characters");
        assertThat(count("life_result WHERE account_id = ?", account)).isEqualTo(1);
    }

    @Test
    void whatTheDatabaseRefusesIsRefusedNotTakenForADuplicate() throws Exception {
        long account = newAccount();
        db.execute("ALTER TABLE life_result MODIFY room_id VARCHAR(2) COLLATE ascii_bin NOT NULL");
        try {
            Answer answer = results(life(account, minutesAgo(1)).roomId("1-77").build(), life(account, minutesAgo(1)).roomId("1").build());
            assertThat(answer.at("stored").asInt()).isEqualTo(1);
            assertThat(answer.at("duplicates").asInt()).isZero();
            assertThat(answer.text("refused.0.reason")).startsWith("the database refused it: Data truncation");
            assertThat(count("player_stats WHERE account_id = ? AND games = 1", account)).as("nothing of the refused life").isEqualTo(1);
        } finally {
            db.execute("ALTER TABLE life_result MODIFY room_id VARCHAR(24) COLLATE ascii_bin NOT NULL");
        }
    }

    @Test
    void theSameLifeFromTwoCallsAtOnceIsStoredOnce() throws Exception {
        long account = newAccount();
        for (int round = 0; round < 5; round++) {
            LifeResult life = life(account, minutesAgo(1)).build();
            List<Answer> answers = parallel(2, i -> () -> results(life));
            assertThat(answers.stream().mapToInt(a -> a.at("stored").asInt()).sum()).as(answers.toString()).isEqualTo(1);
            assertThat(answers.stream().mapToInt(a -> a.at("duplicates").asInt()).sum()).as(answers.toString()).isEqualTo(1);
        }
        assertThat(count("player_stats WHERE account_id = ? AND games = 5", account)).isEqualTo(1);
        assertThat(count("outbox WHERE aggregate_id = ? AND type = 'ResultRecorded'", account)).isEqualTo(5);
    }

    @Test
    void atMost500ResultsInOneCall() throws Exception {
        LifeResult[] lives = new LifeResult[501];
        for (int i = 0; i < lives.length; i++) {
            lives[i] = life(newAccount(), minutesAgo(1)).build();
        }
        Answer answer = results(lives);
        assertThat(answer.getStatus()).isEqualTo(413);
        assertThat(answer.errorCode()).isEqualTo("RESULTS_TOO_MANY");
        assertThat(count("life_result")).isZero();
    }

    @Test
    void onlyWithTheInternalToken() throws Exception {
        assertThat(send(MockMvcRequestBuilders.post("/internal/results"), "[]").getStatus()).isEqualTo(401);
        assertThat(send(MockMvcRequestBuilders.post("/internal/results").header("X-Internal-Token", "wrong"), "[]").getStatus())
                .isEqualTo(401);
        assertThat(results().at("stored").asInt()).isZero();
    }

    @Test
    void myLivesNewestFirstPageByPage() throws Exception {
        long account = newAccount();
        played(life(account, minutesAgo(30)).score(100L).build(), life(account, minutesAgo(20)).score(200L).build(),
                life(account, minutesAgo(10)).score(300L).endReason("LEFT").build(), life(newAccount(), minutesAgo(5)).build());

        Answer first = get(account, "/me/matches?limit=2");
        assertThat(first.getStatus()).isEqualTo(200);
        assertThat(first.at("items")).hasSize(2);
        assertThat(first.at("items.0.score").asLong()).isEqualTo(300);
        assertThat(first.text("items.0.endReason")).isEqualTo("LEFT");
        assertThat(first.at("items.0.node").isMissingNode()).as("the node is for admins").isTrue();
        assertThat(first.at("items.1.score").asLong()).isEqualTo(200);

        Answer second = get(account, "/me/matches?limit=2&cursor=" + first.text("nextCursor"));
        assertThat(second.at("items")).hasSize(1);
        assertThat(second.at("items.0.score").asLong()).isEqualTo(100);
        assertThat(second.at("nextCursor").isNull()).isTrue();
    }
}
