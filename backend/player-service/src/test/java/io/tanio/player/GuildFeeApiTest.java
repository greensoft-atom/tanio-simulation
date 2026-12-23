package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.test.Answer;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** POST /internal/players/{id}/guild-fee: step 2 of a new guild (database.md §5, D154). The gems are taken once per guild id. */
class GuildFeeApiTest extends ApiTest {

    @Test
    void onlyWithTheInternalToken() throws Exception {
        long account = newPlayer(10, 600, 0);
        assertThat(send(MockMvcRequestBuilders.post("/internal/players/{id}/guild-fee", account).contentType(MediaType.APPLICATION_JSON),
                body(1, "Tank Lords", "TL")).getStatus()).isEqualTo(401);
        assertThat(wallet(account)).isEqualTo("[600, 0]");
    }

    @Test
    void theFeeIsTakenOncePerGuild() throws Exception {
        long account = newPlayer(10, 1200, 0);
        long vipPoints = player("vip_points", account);

        Answer paid = fee(account, 9001, "Tank Lords", "TL");
        assertThat(paid.getStatus()).as(paid.getBody().toString()).isEqualTo(200);
        assertThat(paid.at("blue").asLong()).isEqualTo(700);
        Answer again = fee(account, 9001, "Tank Lords", "TL");
        assertThat(again.getStatus()).as("a repeat: the same answer, nothing taken").isEqualTo(200);
        assertThat(again.at("blue").asLong()).isEqualTo(700);

        assertThat(count("wallet_tx WHERE account_id = ? AND reason = 'GUILD_CREATE' AND ref_id = '9001' AND delta = -500", account))
                .isEqualTo(1);
        assertThat(player("vip_points", account)).as("gems spent count for VIP like a purchase").isEqualTo(vipPoints + 500);
        assertThat(fee(account, 9002, "Other Guild", "OG").at("blue").asLong()).as("another guild is another fee").isEqualTo(200);
    }

    @Test
    void notEnoughGemsOrABlockedWordTakeNothing() throws Exception {
        long account = newPlayer(10, 499, 0);
        assertThat(fee(account, 9101, "Tank Lords", "TL").errorCode()).isEqualTo("SHOP_INSUFFICIENT_FUNDS");
        db.update("UPDATE wallet SET balance = 900 WHERE account_id = ? AND currency = 'BLUE'", account);
        assertThat(fee(account, 9102, "TheAdmins", "TA").errorCode()).isEqualTo("GUILD_NAME_NOT_ALLOWED");
        assertThat(fee(account, 9103, "Good Name", "GM").errorCode()).as("the tag too").isEqualTo("GUILD_NAME_NOT_ALLOWED");

        assertThat(wallet(account)).isEqualTo("[900, 0]");
        assertThat(count("wallet_tx WHERE account_id = ? AND reason = 'GUILD_CREATE'", account)).isZero();
    }

    @Test
    void aBannedPlayerPaysNothing() throws Exception {
        long account = newPlayer(10, 900, 0);
        db.update("UPDATE player SET status = 'BANNED' WHERE account_id = ?", account);
        Answer answer = fee(account, 9201, "Tank Lords", "TL");
        assertThat(answer.getStatus()).isEqualTo(403);
        assertThat(answer.errorCode()).isEqualTo("AUTH_BANNED");
        assertThat(wallet(account)).isEqualTo("[900, 0]");
    }

    @Test
    void aFeeThatWasTakenStaysPaidAfterABanOrANewBlockedWord() throws Exception {
        long account = newPlayer(10, 900, 0);
        assertThat(fee(account, 9301, "Lost Answer", "LA").getStatus()).isEqualTo(200);
        db.update("UPDATE player SET status = 'BANNED' WHERE account_id = ?", account);
        assertThat(fee(account, 9301, "Lost Answer", "LA").getStatus()).as("banned after paying: still paid").isEqualTo(200);
        assertThat(fee(account, 9301, "TheAdmins", "TA").getStatus()).as("the words don't matter any more").isEqualTo(200);
        assertThat(fee(account, 9302, "Other Guild", "OG").errorCode()).as("a new guild: banned").isEqualTo("AUTH_BANNED");
        assertThat(wallet(account)).isEqualTo("[400, 0]");
    }

    private Answer fee(long account, long guildId, String name, String tag) throws Exception {
        return send(MockMvcRequestBuilders.post("/internal/players/{id}/guild-fee", account).contentType(MediaType.APPLICATION_JSON)
                .header("X-Internal-Token", "test-token"), body(guildId, name, tag));
    }

    private static String body(long guildId, String name, String tag) {
        return "{\"guildId\": " + guildId + ", \"blue\": 500, \"name\": \"" + name + "\", \"tag\": \"" + tag + "\"}";
    }
}
