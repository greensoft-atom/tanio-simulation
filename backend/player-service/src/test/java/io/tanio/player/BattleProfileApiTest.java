package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.test.Answer;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** GET /internal/players/{id}/battle-profile: what lobby-service puts into the join ticket (lobby.md §4.2). */
class BattleProfileApiTest extends ApiTest {

    @Test
    void onlyWithTheInternalToken() throws Exception {
        long account = newPlayer(1, 0, 0);
        assertThat(send(MockMvcRequestBuilders.get("/internal/players/{id}/battle-profile", account), null).getStatus()).isEqualTo(401);
        assertThat(send(profileRequest(account).header("X-Internal-Token", "wrong"), null).getStatus()).isEqualTo(401);
    }

    @Test
    void theFirstGameCreatesThePlayer() throws Exception {
        long account = 880_001;
        db.update("DELETE FROM player WHERE account_id = ?", account);
        Answer profile = profile(account);
        assertThat(profile.getStatus()).as(profile.getBody().toString()).isEqualTo(200);
        assertThat(profile.at("accountId").asLong()).isEqualTo(account);
        assertThat(profile.text("nickname")).isEqualTo(get(account, "/me").text("nickname"));
        assertThat(profile.at("level").asInt()).isEqualTo(1);
        assertThat(profile.at("bonusPct").toString()).isEqualTo("[0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0]");
        assertThat(profile.at("classes").toString()).contains("SimpleCanon");
        assertThat(profile.at("look").toString()).isEqualTo("{\"avatar\":\"\",\"cannonShape\":\"\",\"skin\":\"\"}");
        assertThat(count("player WHERE account_id = ?", account)).isEqualTo(1);
    }

    @Test
    void featuresAndVipTogetherUpToTheCap() throws Exception {
        long account = newPlayer(40, 0, 0);
        db.update("INSERT INTO player_feature (account_id, feature, level) VALUES (?, 0, 10), (?, 1, 5), (?, 7, 1)", account, account, account);
        db.update("UPDATE player SET vip_level = 5 WHERE account_id = ?", account);
        assertThat(profile(account).at("bonusPct").toString()).as("20+5 and 10+5 and 2+5, the rest VIP only")
                .isEqualTo("[25.0,15.0,5.0,5.0,5.0,5.0,5.0,7.0]");
        assertThat(profile(account).at("vipLevel").asInt()).isEqualTo(5);
        assertThat(profile(account).at("stars").asInt()).isEqualTo(get(account, "/me").at("cannon.stars").asInt());
        setting("bonus.cap-pct", 12);
        try {
            assertThat(profile(account).at("bonusPct").toString()).isEqualTo("[12.0,12.0,5.0,5.0,5.0,5.0,5.0,7.0]");
        } finally {
            setting("bonus.cap-pct", 25);
        }
    }

    @Test
    void theLookAsItemCodes() throws Exception {
        long account = newPlayer(1, 0, 0);
        db.update("INSERT INTO loadout (account_id, skin_item_id) VALUES (?, 62) ON DUPLICATE KEY UPDATE skin_item_id = 62", account);
        assertThat(profile(account).text("look.skin")).isEqualTo("SKIN_Blue");
    }

    @Test
    void theEquipmentOfTheSlotsWithWhatIsOwned() throws Exception {
        long account = newPlayer(1, 0, 0);
        assertThat(profile(account).at("equipment").toString()).isEqualTo("{}");

        // MINE 7, SCOPE used up, CAMO_NET owned but in no slot, LEVEL_UP 1
        db.update("INSERT INTO inventory (account_id, item_def_id, quantity, acquired_at) VALUES (?, 141, 7, NOW(3)), (?, 143, 0, NOW(3)),"
                + " (?, 142, 2, NOW(3)), (?, 140, 1, NOW(3))", account, account, account, account);
        db.update("UPDATE loadout SET slot1_item_id = 143, slot2_item_id = 141, slot3_item_id = NULL, slot4_item_id = 140 WHERE account_id = ?",
                account);
        assertThat(profile(account).at("equipment").toString()).as("in slot order, without empty and used-up slots")
                .isEqualTo("{\"MINE\":7,\"LEVEL_UP\":1}");
    }

    @Test
    void aBannedOrDeletedAccountCantPlay() throws Exception {
        long banned = newPlayer(1, 0, 0);
        db.update("UPDATE player SET status = 'BANNED' WHERE account_id = ?", banned);
        Answer answer = profile(banned);
        assertThat(answer.getStatus()).isEqualTo(403);
        assertThat(answer.errorCode()).isEqualTo("AUTH_BANNED");
        long deleted = newPlayer(1, 0, 0);
        db.update("UPDATE player SET status = 'DELETED' WHERE account_id = ?", deleted);
        assertThat(profile(deleted).errorCode()).isEqualTo("AUTH_BANNED");
    }

    private Answer profile(long account) throws Exception {
        return send(profileRequest(account).header("X-Internal-Token", "test-token"), null);
    }

    private static MockHttpServletRequestBuilder profileRequest(long account) {
        return MockMvcRequestBuilders.get("/internal/players/{id}/battle-profile", account);
    }
}
