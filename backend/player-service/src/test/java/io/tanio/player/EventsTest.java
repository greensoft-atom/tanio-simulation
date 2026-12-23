package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.test.Answer;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** How events of other services arrive. */
class EventsTest extends ApiTest {

    private static final Instant NOON = Instant.parse("2026-12-21T12:00:00Z");

    @Test
    void onlyWithTheInternalToken() throws Exception {
        assertThat(send(internal(), "{'events': []}").errorCode()).isEqualTo("AUTH_REQUIRED");
        assertThat(send(internal().header("X-Internal-Token", "wrong"), "{'events': []}").getStatus()).isEqualTo(401);
        assertThat(events().getStatus()).isEqualTo(200);
    }

    @Test
    void aNewAccountGetsAPlayer() throws Exception {
        assertThat(events(registered(201), registered(202)).getBody().get("done")).hasSize(2);
        assertThat(count("player WHERE account_id IN (201, 202)")).isEqualTo(2);
        assertThat(count("wallet WHERE account_id = 201")).isEqualTo(2);
        assertThat(events(registered(201)).getBody().get("done")).as("another event for the same account changes nothing").hasSize(1);
        assertThat(get(201, "/me").getStatus()).isEqualTo(200);
    }

    @Test
    void theEventAndTheFirstRequestAtTheSameMoment() throws Exception {
        for (int account = 210; account < 230; account++) {
            int id = account;
            List<Answer> answers = parallel(4, i -> i % 2 == 0 ? () -> events(registered(id)) : () -> get(id, "/me"));
            assertThat(answers).allSatisfy(a -> assertThat(a.getStatus()).isEqualTo(200));
            assertThat(answers.get(0).getBody().get("refused")).isEmpty();
            assertThat(count("player WHERE account_id = ?", account)).isEqualTo(1);
        }
    }

    @Test
    void aBannedPlayerCanLookButNotChange() throws Exception {
        long account = newPlayer(2, 1000, 1000);
        events(status(account, "BANNED", NOON));
        assertThat(post(account, "/me/features/0/upgrade", "{'currency': 'BLUE', 'expectedPrice': 100}").errorCode()).isEqualTo("AUTH_BANNED");
        assertThat(post(account, "/me/wallet/convert", "{'redAmount': 1, 'expectedBlue': 10}").errorCode()).isEqualTo("AUTH_BANNED");
        assertThat(get(account, "/me").getStatus()).isEqualTo(200);
        assertThat(wallet(account)).isEqualTo("[1000, 1000]");
        events(status(account, "ACTIVE", NOON.plusSeconds(60)));
        assertThat(post(account, "/me/features/0/upgrade", "{'currency': 'BLUE', 'expectedPrice': 100}").getStatus()).isEqualTo(200);
    }

    @Test
    void aDeletedAccountLosesItsName() throws Exception {
        long account = newPlayer(3, 100, 0);
        assertThat(put(account, "/me/birthday", "{'month': 5, 'day': 1}").getStatus()).isEqualTo(200);
        events(status(account, "DELETED", NOON));
        assertThat(db.queryForMap("SELECT nickname, birth_month, status FROM player WHERE account_id = ?", account))
                .containsEntry("nickname", "~" + account).containsEntry("birth_month", null).containsEntry("status", "DELETED");
        assertThat(get(newPlayer(1, 0, 0), "/players/" + account).errorCode()).isEqualTo("PLAYER_NOT_FOUND");
        assertThat(wallet(account)).as("the history stays").isEqualTo("[100, 0]");
        events(status(account, "ACTIVE", NOON.plusSeconds(60)));
        assertThat(statusOf(account)).as("deleted is final").isEqualTo("DELETED");
    }

    @Test
    void anOldBanThatArrivesLateIsIgnored() throws Exception {
        long account = newPlayer(1, 0, 0);
        events(status(account, "ACTIVE", NOON.plusSeconds(60)));
        assertThat(events(status(account, "BANNED", NOON)).getBody().get("done")).hasSize(1);
        assertThat(statusOf(account)).isEqualTo("ACTIVE");
    }

    @Test
    void aBanBeforeTheFirstRequestCounts() throws Exception {
        events(status(240, "BANNED", NOON));
        assertThat(get(240, "/me").getStatus()).isEqualTo(200);
        assertThat(statusOf(240)).isEqualTo("BANNED");
    }

    @Test
    void theSameEventTwiceCountsOnce() throws Exception {
        long account = newPlayer(1, 0, 0);
        String ban = status(account, "BANNED", NOON);
        events(ban);
        db.update("UPDATE player SET status = 'ACTIVE' WHERE account_id = ?", account);
        assertThat(events(ban, ban).getBody().get("done")).hasSize(2);
        assertThat(statusOf(account)).as("the repeat had no effect").isEqualTo("ACTIVE");
    }

    @Test
    void aBadEventIsRefusedAndStopsOnlyItsOwnAccount() throws Exception {
        long a = newPlayer(1, 0, 0);
        long b = newPlayer(1, 0, 0);
        Answer answer = events(event(a, "SomethingNew", "{}", NOON), status(a, "BANNED", NOON), status(b, "BANNED", NOON),
                status(b, "NO_SUCH_STATUS", NOON.plusSeconds(1)));
        assertThat(answer.getBody().get("done")).hasSize(1);
        assertThat(answer.getBody().get("refused")).hasSize(2);
        assertThat(answer.text("refused.0.reason")).contains("no handler for SomethingNew");
        assertThat(statusOf(a)).isEqualTo("ACTIVE");
        assertThat(statusOf(b)).isEqualTo("BANNED");
        assertThat(count("processed_event WHERE type = 'SomethingNew'")).as("so it can come again").isZero();
    }

    @Test
    void aGuildPayoutArrivesOnceAlsoForABannedPlayer() throws Exception {
        long account = newPlayer(1, 100, 7);
        events(status(account, "BANNED", NOON));
        String payout = payout(account, 9001, 40);
        assertThat(events(payout, payout).getBody().get("done")).hasSize(2);
        assertThat(events(payout(account, 9001, 40)).getBody().get("done")).as("the same payout id in another event").hasSize(1);
        assertThat(wallet(account)).isEqualTo("[140, 7]");
        assertThat(db.queryForObject("SELECT CONCAT(delta, ' ', ref_id) FROM wallet_tx WHERE account_id = ? AND reason = 'GUILD_PAYOUT'",
                String.class, account)).isEqualTo("40 9001");

        long fresh = newAccount();
        assertThat(events(payout(fresh, 9002, 25)).getBody().get("done")).as("no player row yet").hasSize(1);
        assertThat(wallet(fresh)).isEqualTo("[25, 0]");
    }

    @Test
    void theGuildComesFromLobbyAndGoesOnToTheBoards() throws Exception {
        long account = newPlayer(1, 0, 0);
        long viewer = newPlayer(1, 0, 0);
        long guild = 7_000_001;
        assertThat(events(guildCard(guild, "Wolves", "'WOLF'", 1), membership(account, guild, 1)).getBody().get("done")).hasSize(2);
        assertThat(player("guild_id", account)).isEqualTo(guild);
        assertThat(player("profile_version", account)).as("others see it").isEqualTo(2);
        assertThat(lastCard(account)).as("ProfileChanged to ranking").contains("\"guildId\":" + guild).contains("\"profileVersion\":2");
        JsonNode card = get(viewer, "/players/" + account).getBody().get("guild");
        assertThat(card.toString()).isEqualTo("{\"id\":" + guild + ",\"name\":\"Wolves\",\"tag\":\"WOLF\",\"level\":1}");

        events(membership(account, null, 0));
        events(guildCard(guild, "Old", "'OLD'", 0));
        assertThat(player("guild_id", account)).as("older versions are ignored").isEqualTo(guild);
        assertThat(player("profile_version", account)).isEqualTo(2);
        assertThat(get(viewer, "/players/" + account).text("guild.tag")).isEqualTo("WOLF");
        events(membership(account, guild, 1));
        assertThat(lastCard(account)).as("the same version again (an admin sends all cards): ranking gets it again too")
                .contains("\"guildId\":" + guild).contains("\"profileVersion\":3");

        events(guildCard(guild, "Wolf Pack", "'WOLF'", 2));
        assertThat(get(viewer, "/players/" + account).text("guild.name")).isEqualTo("Wolf Pack");
        events(membership(account, null, 2));
        assertThat(db.queryForObject("SELECT guild_id FROM player WHERE account_id = ?", Long.class, account)).as("left").isNull();
        assertThat(lastCard(account)).contains("\"guildId\":null").contains("\"profileVersion\":4");
        assertThat(get(viewer, "/players/" + account).getBody().get("guild").isNull()).isTrue();
        db.update("UPDATE player SET guild_id = 555 WHERE account_id = ?", account);
        events(membership(account, null, 2));
        assertThat(db.queryForObject("SELECT guild_id FROM player WHERE account_id = ?", Long.class, account))
                .as("the same version repairs a wrong copy").isNull();

        events(membership(account, guild, 3), guildCard(guild, "~" + guild, "null", 3));
        assertThat(get(viewer, "/players/" + account).getBody().get("guild").isNull()).as("disbanded: not shown").isTrue();
        long fresh = newAccount();
        assertThat(events(membership(fresh, guild, 1)).getBody().get("done")).as("no player row yet").hasSize(1);
        assertThat(player("guild_id", fresh)).isEqualTo(guild);
    }

    private String lastCard(long account) {
        return db.queryForObject("SELECT payload FROM outbox WHERE aggregate_id = ? AND type = 'ProfileChanged' AND destination = 'ranking'"
                + " ORDER BY id DESC LIMIT 1", String.class, account).replace(" ", "");
    }

    private static String guildCard(long guild, String name, String tag, long version) {
        return event(guild, "GuildChanged", "{'name': '" + name + "', 'tag': " + tag + ", 'level': 1, 'version': " + version + "}", NOON);
    }

    private static String membership(long account, Long guild, long version) {
        return event(account, "GuildMembershipChanged", "{'guildId': " + guild + ", 'version': " + version + "}", NOON);
    }

    private static String payout(long account, long payoutId, long blue) {
        return event(account, "GuildPayoutIssued", "{'payoutId': " + payoutId + ", 'guildId': 77, 'blue': " + blue + ", 'phraseId': 1}",
                NOON);
    }

    private Answer events(String... events) throws Exception {
        return send(internal().header("X-Internal-Token", "test-token"), "{'events': [" + String.join(",", events) + "]}");
    }

    private static MockHttpServletRequestBuilder internal() {
        return MockMvcRequestBuilders.post("/internal/events");
    }

    private static String registered(long account) {
        return event(account, "AccountRegistered", "{}", NOON);
    }

    private static String status(long account, String status, Instant at) {
        return event(account, "AccountStatusChanged", "{'status': '" + status + "'}", at);
    }

    private static String event(long account, String type, String payload, Instant at) {
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': '" + type + "', 'aggregateId': " + account
                + ", 'occurredAt': '" + at + "', 'payload': " + payload + "}";
    }

    private String statusOf(long account) {
        return db.queryForObject("SELECT status FROM player WHERE account_id = ?", String.class, account);
    }
}
