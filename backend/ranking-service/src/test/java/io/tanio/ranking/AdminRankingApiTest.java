package io.tanio.ranking;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.test.Answer;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** /api/v1/admin/ranking (administration.md §4.4). */
class AdminRankingApiTest extends ApiTest {

    @Test
    void anAdminSeesTheLivesWithNodeRoomAndKiller() throws Exception {
        long a = newAccount();
        played(life(a, minutesAgo(3)).node(2).roomId("2-5").killerAccountId(77L).build());

        Answer answer = get(ADMIN, "/admin/ranking/players/{id}/results", a);
        assertThat(answer.getStatus()).isEqualTo(200);
        assertThat(answer.at("items.0.node").asInt()).isEqualTo(2);
        assertThat(answer.text("items.0.roomId")).isEqualTo("2-5");
        assertThat(answer.at("items.0.killerAccountId").asLong()).isEqualTo(77);
        assertThat(answer.at("items.0.earned").asLong()).isEqualTo(900);
        assertThat(answer.text("items.0.receivedAt")).isNotEmpty();
        assertThat(get(a, "/admin/ranking/players/{id}/results", a).getStatus()).as("not for players").isEqualTo(403);
    }

    @Test
    void clearingTheBoardsOfACheaterKeepsItsLivesAndStats() throws Exception {
        long cheater = newAccount();
        long other = newAccount();
        cardOf(cheater, other);
        played(life(cheater, minutesAgo(2)).score(99_999L).kills(50).build(), life(other, minutesAgo(2)).build());

        assertThat(post(ADMIN, "/admin/ranking/players/{id}/clear-boards", "{}", cheater).errorCode()).isEqualTo("VALIDATION_FAILED");
        Answer answer = post(ADMIN, "/admin/ranking/players/{id}/clear-boards", "{'reason': 'aimbot, ticket 17'}", cheater);

        assertThat(answer.getStatus()).isEqualTo(200);
        assertThat(answer.at("deleted").asInt()).as("score and kills of 4 periods").isEqualTo(8);
        assertThat(count("leaderboard_entry WHERE subject_id = ?", cheater)).isZero();
        assertThat(count("leaderboard_entry WHERE subject_id = ?", other)).isEqualTo(8);
        assertThat(count("life_result WHERE account_id = ?", cheater)).isEqualTo(1);
        assertThat(count("player_stats WHERE account_id = ?", cheater)).isEqualTo(1);
        Map<String, Object> audit = db.queryForMap("SELECT action, target_id, reason FROM admin_audit ORDER BY id DESC LIMIT 1");
        assertThat(audit).containsEntry("action", "BOARDS_CLEAR").containsEntry("target_id", String.valueOf(cheater))
                .containsEntry("reason", "aimbot, ticket 17");
        assertThat(get(other, "/leaderboards/score?mode=FFA&period=all").at("entries")).as("the cache is cleared").hasSize(1);
    }

    @Test
    void theFirstDayOfTheSeasonsIsAMondayAndStaysOnceASeasonHasResults() throws Exception {
        String path = "/admin/ranking/settings/season.first-day";
        db.update("UPDATE setting SET value = '\"2099-01-05\"' WHERE name = 'season.first-day'");
        settings.readAgain();
        assertThat(put(ADMIN, path, "{'value': '2027-1-4', 'reason': 'test'}").errorCode()).isEqualTo("SETTING_WRONG_VALUE");
        Answer sunday = put(ADMIN, path, "{'value': '2027-01-03', 'reason': 'test'}");
        assertThat(sunday.errorCode()).isEqualTo("SETTING_WRONG_VALUE");
        assertThat(sunday.text("error.message")).contains("SUNDAY");
        assertThat(put(ADMIN, path, "{'value': 20270104, 'reason': 'test'}").errorCode()).isEqualTo("SETTING_WRONG_TYPE");
        assertThat(put(ADMIN, path, "{'value': '2027-01-04', 'reason': 'test'}").getStatus()).as("no season has results").isEqualTo(200);

        String monday = clock.instant().atZone(java.time.ZoneOffset.UTC).toLocalDate().with(java.time.DayOfWeek.MONDAY).toString();
        assertThat(put(ADMIN, path, "{'value': '" + monday + "', 'reason': 'test'}").getStatus()).isEqualTo(200);
        played(life(newAccount(), minutesAgo(1)).build());
        Answer moved = put(ADMIN, path, "{'value': '2027-01-04', 'reason': 'test'}");
        assertThat(moved.errorCode()).as("S1 has results now").isEqualTo("SETTING_WRONG_VALUE");
        assertThat(put(ADMIN, path, "{'value': '" + monday + "', 'reason': 'test'}").getStatus()).as("the same value").isEqualTo(200);
        assertThat(db.queryForObject("SELECT value->>'$' FROM setting WHERE name = 'season.first-day'", String.class)).isEqualTo(monday);
    }
}
