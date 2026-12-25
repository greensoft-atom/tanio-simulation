package io.tanio.ranking;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.NightlyCheck;
import io.tanio.common.data.PurgeJob;
import io.tanio.common.data.PurgeRules;
import io.tanio.game.result.LifeResult;
import io.tanio.game.result.MatchPart;
import io.tanio.test.Answer;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The final lives of a match (ranking.md §11, D171): the match once, a row per player, the wins in the statistics and on the board,
 * the event fields for player-service and the lobby, the lists of players and admins.
 */
class MatchResultsApiTest extends ApiTest {

    private static final int BLUE = 1;
    private static final int RED = 2;
    private static final int GREEN = 3;

    @Autowired
    List<NightlyCheck> checks;
    @Autowired
    PurgeJob purge;
    @Autowired
    PurgeRules rules;

    /** Each match takes its players with it (ON DELETE CASCADE): 40 matches per statement, so at most 1,000 rows (D192). */
    @Test
    void oldMatchesGoWithTheirPlayers() {
        purge.run(); // what other tests left
        Timestamp old = Timestamp.from(clock.instant().minus(Duration.ofDays(36)).truncatedTo(ChronoUnit.MILLIS));
        db.update("INSERT INTO match_result (match_id, mode, node, room_id, started_at, ended_at, end_reason, counted, received_at)"
                + " WITH RECURSIVE n (i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 120)"
                + " SELECT UUID_TO_BIN(UUID()), 'FFA', 1, 'old-1', ?, ?, 'TIME', TRUE, ? FROM n", old, old, old);
        db.update("INSERT INTO match_participant (match_id, account_id, team, qualified, score, kills, play_seconds, ended_at)"
                + " SELECT m.match_id, a.id, 1, TRUE, 0, 0, 60, m.ended_at FROM match_result m, (SELECT 1 AS id UNION ALL SELECT 2) a"
                + " WHERE m.room_id = 'old-1'");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM match_participant WHERE ended_at = ?", Long.class, old)).isEqualTo(240);
        assertThat(rules.getRules().get("matches").getRows()).as("PurgeJobTest: the rule's rows are the LIMIT").isEqualTo(40);

        purge.run();

        assertThat(db.queryForObject("SELECT last_result FROM job_lock WHERE name = 'purge'", String.class))
                .matches(".*\\bmatches 120\\b.*");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM match_result WHERE room_id = 'old-1'", Long.class)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM match_participant WHERE ended_at = ?", Long.class, old)).isZero();
    }

    @Test
    void theFinalLivesOfAMatchGiveTheMatchItsPlayersAndTheirWins() throws Exception {
        long blue = newAccount();
        long red = newAccount();
        long deadBlue = newAccount();
        cardOf(blue, red, deadBlue);
        UUID matchId = UUID.randomUUID();
        Instant end = minutesAgo(1);
        LifeResult blueLife = finalLife(blue, part(matchId, end, BLUE, BLUE).kills(4).score(2500L).players(3).build()).kills(1)
                .guildId(77L).build();
        LifeResult redLife = finalLife(red, part(matchId, end, BLUE, RED).players(3).build()).build();
        LifeResult empty = emptyFinal(deadBlue, part(matchId, end, BLUE, BLUE).seconds(70).players(3).build());
        played(blueLife, redLife, empty);
        assertThat(results(blueLife, redLife, empty).at("duplicates").asInt()).as("sent again").isEqualTo(3);

        Map<String, Object> match = db.queryForMap("SELECT mode, node, room_id, winner_team, end_reason, counted FROM match_result");
        assertThat(match).containsEntry("mode", "DOMINATION").containsEntry("node", 2).containsEntry("room_id", "2-7")
                .containsEntry("winner_team", BLUE).containsEntry("end_reason", "GOAL").containsEntry("counted", true);
        assertThat(count("match_participant WHERE match_id = UUID_TO_BIN(?)", matchId.toString())).isEqualTo(3);
        assertThat(count("life_result WHERE match_id = UUID_TO_BIN(?)", matchId.toString())).isEqualTo(3);
        assertThat(db.queryForObject("SELECT won FROM match_participant WHERE account_id = ?", Boolean.class, red)).isFalse();
        assertThat(stats(blue)).containsEntry("games", 1L).containsEntry("wins", 1L).containsEntry("kills", 1L);
        assertThat(stats(red)).containsEntry("games", 1L).containsEntry("wins", 0L);
        assertThat(stats(deadBlue)).as("the empty final life is no life").containsEntry("games", 0L).containsEntry("wins", 1L);
        assertThat(count("leaderboard_entry WHERE board = 'wins' AND subject_id = ? AND value = 1", blue)).as("4 periods").isEqualTo(4);
        assertThat(count("leaderboard_entry WHERE board = 'wins' AND subject_id = ?", red)).isZero();
        assertThat(count("leaderboard_entry WHERE board = 'score' AND subject_id = ?", deadBlue)).isZero();
        assertThat(count("leaderboard_entry WHERE board = 'wins' AND subject_id = ?", deadBlue)).isEqualTo(4);

        assertThat(count("outbox WHERE destination = 'lobby' AND type = 'MatchRecorded'")).as("once per match").isEqualTo(1);
        JsonNode recorded = json.readTree(db.queryForObject("SELECT payload FROM outbox WHERE type = 'MatchRecorded'"
                + " AND event_id = UUID_TO_BIN(?)", String.class, matchId.toString()));
        assertThat(recorded.get("matchId").asText()).isEqualTo(matchId.toString());
        assertThat(recorded.get("winner").asInt()).isEqualTo(BLUE);
        assertThat(recorded.get("participants")).hasSize(3);
        assertThat(recorded.at("/participants/0/accountId").asLong()).as("Blue first, the highest score first").isEqualTo(blue);
        assertThat(recorded.at("/participants/0/guildId").asLong()).isEqualTo(77L);
        assertThat(recorded.at("/participants/0/kills").asInt()).isEqualTo(4);
        assertThat(recorded.at("/participants/2/won").asBoolean()).isFalse();
        assertThat(recorded.at("/participants/0/place").isIntegralNumber()).as("no place outside a Guild Clash").isFalse();
        assertThat(recorded.at("/participants/0/teamScore").isIntegralNumber()).isFalse();
        assertThat(count("match_participant WHERE account_id = ? AND place IS NULL AND team_score IS NULL", blue)).isEqualTo(1);

        JsonNode won = payload(blueLife);
        assertThat(won.get("qualified").asBoolean()).isTrue();
        assertThat(won.get("won").asBoolean()).isTrue();
        assertThat(won.get("endReason").asText()).isEqualTo("MATCH_END");
        assertThat(payload(redLife).get("won").asBoolean()).isFalse();
        assertThat(payload(empty).get("maxLevel").asInt()).isZero();

        Answer mine = get(blue, "/me/match-results");
        assertThat(mine.getStatus()).isEqualTo(200);
        assertThat(mine.at("items")).hasSize(1);
        assertThat(mine.text("items.0.matchId")).isEqualTo(matchId.toString());
        assertThat(mine.text("items.0.mode")).isEqualTo("DOMINATION");
        assertThat(mine.text("items.0.outcome")).isEqualTo("WON");
        assertThat(mine.text("items.0.endReason")).isEqualTo("GOAL");
        assertThat(mine.at("items.0.winner").asInt()).isEqualTo(BLUE);
        assertThat(mine.at("items.0.team").asInt()).isEqualTo(BLUE);
        assertThat(mine.at("items.0.qualified").asBoolean()).isTrue();
        assertThat(mine.at("items.0.kills").asInt()).isEqualTo(4);
        assertThat(mine.at("items.0.score").asLong()).isEqualTo(2500);
        assertThat(get(red, "/me/match-results").text("items.0.outcome")).isEqualTo("LOST");
        assertThat(get(deadBlue, "/me/matches").at("items")).as("no empty lives in my lives").isEmpty();
        assertThat(get(deadBlue, "/me/match-results").at("items")).hasSize(1);
        Answer board = get(red, "/leaderboards/wins?mode=DOMINATION&period=day");
        assertThat(board.getStatus()).isEqualTo(200);
        assertThat(board.at("entries")).hasSize(2);
        assertThat(board.at("me").isNull()).as("no win, no entry").isTrue();

        Answer details = get(ADMIN, "/admin/ranking/matches/{id}", matchId.toString());
        assertThat(details.getStatus()).isEqualTo(200);
        assertThat(details.at("node").asInt()).isEqualTo(2);
        assertThat(details.text("roomId")).isEqualTo("2-7");
        assertThat(details.at("counted").asBoolean()).isTrue();
        assertThat(details.at("players")).hasSize(3);
        assertThat(details.at("players.0.accountId").asLong()).as("Blue first, then by score").isEqualTo(blue);
        assertThat(details.at("players.2.accountId").asLong()).isEqualTo(red);
        assertThat(details.at("players.2.won").asBoolean()).isFalse();
        assertThat(get(ADMIN, "/admin/ranking/players/{id}/match-results", red).at("items")).hasSize(1);
        Answer lives = get(ADMIN, "/admin/ranking/players/{id}/results", deadBlue);
        assertThat(lives.at("items")).as("the admin sees the empty final life").hasSize(1);
        assertThat(lives.text("items.0.matchId")).isEqualTo(matchId.toString());
        assertThat(get(red, "/admin/ranking/matches/{id}", matchId.toString()).getStatus()).isEqualTo(403);
        assertThat(get(ADMIN, "/admin/ranking/matches/{id}", UUID.randomUUID().toString()).errorCode()).isEqualTo("MATCH_NOT_FOUND");
        assertThat(get(ADMIN, "/admin/ranking/matches/{id}", "nope").errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void aDrawAndAMatchThatDidntCountPayNoWin() throws Exception {
        long a = newAccount();
        long b = newAccount();
        UUID draw = UUID.randomUUID();
        UUID notCounted = UUID.randomUUID();
        played(finalLife(a, part(draw, minutesAgo(30), 0, BLUE).endReason("TIME").won(null).build()).build(),
                finalLife(a, part(notCounted, minutesAgo(10), BLUE, BLUE).endReason("FORFEIT").counted(false).qualified(false).build())
                        .build(),
                finalLife(b, part(notCounted, minutesAgo(10), BLUE, RED).endReason("FORFEIT").counted(false).qualified(false).build())
                        .build());

        assertThat(db.queryForObject("SELECT winner_team FROM match_result WHERE match_id = UUID_TO_BIN(?)", Integer.class,
                draw.toString())).as("a draw").isNull();
        assertThat(stats(a)).containsEntry("games", 2L).containsEntry("wins", 0L);
        assertThat(count("leaderboard_entry WHERE board = 'wins'")).isZero();
        Answer mine = get(a, "/me/match-results?limit=1");
        assertThat(mine.text("items.0.outcome")).isEqualTo("WON");
        assertThat(mine.at("items.0.qualified").asBoolean()).isFalse();
        assertThat(mine.at("items.0.counted").asBoolean()).isFalse();
        Answer older = get(a, "/me/match-results?limit=1&cursor=" + mine.text("nextCursor"));
        assertThat(older.text("items.0.outcome")).isEqualTo("DRAW");
        assertThat(older.at("items.0.winner").asInt()).isZero();
        assertThat(older.at("nextCursor").isNull()).isTrue();
        assertThat(payload(finalLifeOf(a, draw)).get("won").isNull()).isTrue();
    }

    @Test
    void theLobbyGetsACountedMatchWhenAllItsFinalLivesAreStored() throws Exception {
        long a = newAccount();
        long b = newAccount();
        UUID counted = UUID.randomUUID();
        UUID notCounted = UUID.randomUUID();
        played(finalLife(a, part(counted, minutesAgo(3), BLUE, BLUE).build()).build());
        assertThat(count("outbox WHERE type = 'MatchRecorded'")).as("1 of 2 final lives").isZero();
        played(finalLife(b, part(counted, minutesAgo(3), BLUE, RED).build()).build());
        assertThat(count("outbox WHERE type = 'MatchRecorded' AND event_id = UUID_TO_BIN(?)", counted.toString())).isEqualTo(1);

        played(finalLife(a, part(notCounted, minutesAgo(1), BLUE, BLUE).counted(false).qualified(false).build()).build(),
                finalLife(b, part(notCounted, minutesAgo(1), BLUE, RED).counted(false).qualified(false).build()).build());
        assertThat(count("outbox WHERE type = 'MatchRecorded'")).as("nothing for a match that didn't count").isEqualTo(1);
    }

    @Test
    void aGuildMatchGoesToTheLobbyWithItsIdAlsoWhenItDidntCount() throws Exception {
        UUID match = UUID.randomUUID();
        long blue = newAccount();
        played(finalLife(blue, part(match, minutesAgo(2), 0, BLUE).endReason("VOID").counted(false).qualified(false)
                        .guildMatchId(44L).build()).mode("GUILD_WAR").build(),
                finalLife(newAccount(), part(match, minutesAgo(2), 0, RED).endReason("VOID").counted(false).qualified(false)
                        .guildMatchId(44L).build()).mode("GUILD_WAR").build());
        assertThat(get(blue, "/me/match-results").text("items.0.outcome")).as("not played: no draw").isEqualTo("NONE");

        assertThat(count("match_result WHERE match_id = UUID_TO_BIN(?) AND guild_match_id = 44 AND end_reason = 'VOID' AND NOT counted",
                match.toString())).isEqualTo(1);
        JsonNode recorded = json.readTree(db.queryForObject("SELECT payload FROM outbox WHERE type = 'MatchRecorded'"
                + " AND event_id = UUID_TO_BIN(?)", String.class, match.toString()));
        assertThat(recorded.get("guildMatchId").asLong()).as("the lobby ends its guild match with it (D174)").isEqualTo(44);
        assertThat(recorded.get("endReason").asText()).isEqualTo("VOID");
        assertThat(recorded.get("mode").asText()).isEqualTo("GUILD_WAR");
        assertThat(recorded.get("participants")).hasSize(2);

        long friend = newAccount();
        LifeResult challenge = life(friend, minutesAgo(1)).mode("GUILD_WAR").score(900L).kills(4).friendly(true).build();
        played(challenge);
        assertThat(count("leaderboard_entry WHERE subject_id = ?", friend)).as("a challenge is on no board (D165)").isZero();
        assertThat(payload(challenge).get("friendly").asBoolean()).as("and counts for no quest").isTrue();
    }

    @Test
    void aGuildClashPassesThePlacesAndThePointsOfTheSidesOn() throws Exception {
        UUID match = UUID.randomUUID();
        long blue = newAccount();
        long red = newAccount();
        long green = newAccount();
        Instant end = minutesAgo(2);
        played(finalLife(blue, part(match, end, BLUE, BLUE).guildMatchId(45L).players(3).place(1).teamScore(100).build())
                        .mode("GUILD_CLASH").build(),
                finalLife(red, part(match, end, BLUE, RED).guildMatchId(45L).players(3).place(2).teamScore(40).build())
                        .mode("GUILD_CLASH").build(),
                finalLife(green, part(match, end, BLUE, GREEN).guildMatchId(45L).players(3).place(2).teamScore(40).build())
                        .mode("GUILD_CLASH").build());

        assertThat(db.queryForMap("SELECT place, team_score FROM match_participant WHERE account_id = ?", red))
                .containsEntry("place", 2).containsEntry("team_score", 40);
        JsonNode recorded = json.readTree(db.queryForObject("SELECT payload FROM outbox WHERE type = 'MatchRecorded'"
                + " AND event_id = UUID_TO_BIN(?)", String.class, match.toString()));
        assertThat(recorded.get("mode").asText()).isEqualTo("GUILD_CLASH");
        assertThat(recorded.at("/participants/0/place").asInt()).as("Blue").isEqualTo(1);
        assertThat(recorded.at("/participants/0/teamScore").asInt()).isEqualTo(100);
        assertThat(recorded.at("/participants/2/place").asInt()).as("Green shares the 2nd place").isEqualTo(2);
        Answer details = get(ADMIN, "/admin/ranking/matches/{id}", match.toString());
        assertThat(details.at("players.1.place").asInt()).isEqualTo(2);
        assertThat(details.at("players.1.teamScore").asInt()).isEqualTo(40);
    }

    @Test
    void twoFinalLivesStoredAtTheSameMomentTellTheLobbyOnce() throws Exception {
        for (int round = 0; round < 10; round++) {
            long a = newAccount();
            long b = newAccount();
            UUID match = UUID.randomUUID();
            List<Answer> answers = parallel(2, i -> () -> results(finalLife(i == 0 ? a : b, part(match, minutesAgo(2), BLUE, i == 0
                    ? BLUE : RED).build()).build()));
            assertThat(answers).allSatisfy(answer -> assertThat(answer.at("stored").asInt()).isEqualTo(1));
            assertThat(count("outbox WHERE type = 'MatchRecorded' AND event_id = UUID_TO_BIN(?)", match.toString())).as("round " + round)
                    .isEqualTo(1);
        }
    }

    @Test
    void aFinalLifeOfAnOlderGameServerCountsButTellsTheLobbyNothing() throws Exception {
        long a = newAccount();
        long b = newAccount();
        UUID match = UUID.randomUUID();
        played(finalLife(a, part(match, minutesAgo(3), BLUE, BLUE).players(null).build()).build(),
                finalLife(b, part(match, minutesAgo(3), BLUE, RED).players(null).build()).build());
        assertThat(stats(a).get("wins")).isEqualTo(1L);
        assertThat(count("match_result WHERE match_id = UUID_TO_BIN(?) AND players IS NULL", match.toString())).isEqualTo(1);
        assertThat(count("outbox WHERE type = 'MatchRecorded'")).isZero();
    }

    @Test
    void theNightlyCheckNamesACountedMatchWhoseFinalLivesDidntAllArrive() throws Exception {
        UUID old = UUID.randomUUID();
        UUID recent = UUID.randomUUID();
        UUID complete = UUID.randomUUID();
        played(finalLife(newAccount(), part(old, minutesAgo(90), BLUE, BLUE).players(3).build()).build(),
                finalLife(newAccount(), part(old, minutesAgo(90), BLUE, RED).players(3).build()).build(),
                finalLife(newAccount(), part(recent, minutesAgo(10), BLUE, BLUE).build()).build(),
                finalLife(newAccount(), part(complete, minutesAgo(90), BLUE, BLUE).build()).build(),
                finalLife(newAccount(), part(complete, minutesAgo(90), BLUE, RED).build()).build());
        NightlyCheck check = checks.stream().filter(c -> c.name().equals("matches")).findFirst().orElseThrow(IllegalStateException::new);
        List<String> problems = check.problems();
        assertThat(problems).filteredOn(p -> p.contains(old.toString())).singleElement().asString()
                .startsWith("match " + old + ": 2 of 3 final lives").endsWith("/admin/ranking/matches/" + old);
        assertThat(problems).as("not the one of 10 minutes ago, nor the complete one")
                .noneMatch(p -> p.contains(recent.toString()) || p.contains(complete.toString()));
    }

    @Test
    void aStoppedMatchIsNeitherWonNorADraw() throws Exception {
        long a = newAccount();
        played(finalLife(a, part(UUID.randomUUID(), minutesAgo(5), 0, BLUE).endReason("DRAIN").counted(false).qualified(false).won(null)
                .build()).build());

        assertThat(get(a, "/me/match-results").text("items.0.outcome")).isEqualTo("NONE");
    }

    @Test
    void aMatchPartComesOnlyWithAFinalLife() throws Exception {
        long a = newAccount();
        UUID id = UUID.randomUUID();
        Answer answer = results(life(a, minutesAgo(2)).match(part(id, minutesAgo(2), BLUE, BLUE).build()).build(),
                finalLife(a, null).build(),
                finalLife(a, part(id, minutesAgo(2), BLUE, BLUE).counted(false).build()).build());
        assertThat(answer.at("stored").asInt()).isZero();
        assertThat(answer.at("refused")).hasSize(3);
        assertThat(answer.text("refused.0.reason")).contains("MATCH_END");
        assertThat(answer.text("refused.1.reason")).contains("MATCH_END");
        assertThat(answer.text("refused.2.reason")).contains("didn't count");
        assertThat(count("match_result")).isZero();
    }

    // ----------------------------------------------------------------

    /** Domination on node 2, room 2-7: 10 minutes until `end`, a counted match, qualified. */
    private static MatchPart.MatchPartBuilder part(UUID matchId, Instant end, int winner, int team) {
        return MatchPart.builder().matchId(matchId).startedAt(end.minusSeconds(600)).endedAt(end).endReason("GOAL").winner(winner)
                .counted(true).team(team).kills(0).score(0L).seconds(500).qualified(true).won(winner == 0 ? null : winner == team)
                .players(2);
    }

    /** The real final life of a player who was alive at the end. */
    private LifeResult.LifeResultBuilder finalLife(long account, MatchPart part) {
        Instant end = part == null ? minutesAgo(2) : part.getEndedAt();
        return life(account, end).mode("DOMINATION").node(2).roomId("2-7").team(part == null ? BLUE : part.getTeam())
                .endReason("MATCH_END").match(part);
    }

    /** The final life of a player who was dead at the end: nothing in it but the match part. */
    private static LifeResult emptyFinal(long account, MatchPart part) {
        return LifeResult.builder().lifeId(UUID.randomUUID()).accountId(account).mode("DOMINATION").node(2).roomId("2-7")
                .startedAt(part.getEndedAt()).endedAt(part.getEndedAt()).score(0L).earned(0L).maxLevel(0).kills(0).botKills(0).shapes(0)
                .gems(0).activeSeconds(0).endReason("MATCH_END").team(part.getTeam()).match(part).build();
    }

    private Map<String, Object> stats(long account) {
        return db.queryForMap("SELECT games, wins, kills FROM player_stats WHERE account_id = ? AND mode = 'DOMINATION'", account);
    }

    private JsonNode payload(LifeResult life) throws Exception {
        Map<String, Object> event = db.queryForMap("SELECT payload FROM outbox WHERE destination = 'player' AND event_id = UUID_TO_BIN(?)",
                life.getLifeId().toString());
        return json.readTree(event.get("payload").toString());
    }

    private LifeResult finalLifeOf(long account, UUID matchId) {
        String id = db.queryForObject("SELECT BIN_TO_UUID(life_id) FROM life_result WHERE account_id = ? AND match_id = UUID_TO_BIN(?)",
                String.class, account, matchId.toString());
        return LifeResult.builder().lifeId(UUID.fromString(id)).build();
    }
}
