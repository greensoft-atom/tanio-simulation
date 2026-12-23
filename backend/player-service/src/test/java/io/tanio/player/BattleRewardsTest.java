package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tanio.common.data.Transactions;
import io.tanio.common.events.AccountStatus;
import io.tanio.player.me.application.MeService;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.progression.application.BattleRewards;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** ResultRecorded of ranking: exp and arena gems per life (ranking.md §7), and ProfileChanged to ranking and lobby (ranking.md §6). */
class BattleRewardsTest extends ApiTest {

    @Autowired
    Transactions transactions;
    @Autowired
    ProfileService profiles;
    @Autowired
    MeService me;
    @Autowired
    Environment environment;

    /** Noon of yesterday (UTC, the game day of the tests): the rewards look at the age of a life. */
    private Instant noon;

    @BeforeEach
    void yesterdayNoon() {
        noon = clock.instant().truncatedTo(ChronoUnit.DAYS).minus(Duration.ofHours(12));
    }

    @Test
    void aLifeGivesExpLevelsAndGems() throws Exception {
        long account = newPlayer(1, 0, 0);

        assertThat(events(life(account, UUID.randomUUID(), 2000, 240, 10, noon)).getBody().get("done")).hasSize(1);

        // 2000 / 16 + 5 × 4 minutes = 145 exp; level 1 needs 100 → level 2 with 45
        assertThat(player("level", account)).isEqualTo(2);
        assertThat(player("exp", account)).isEqualTo(45);
        assertThat(wallet(account)).as("10 gems × 5 blue").isEqualTo("[50, 0]");
        assertThat(count("wallet_tx WHERE account_id = ? AND reason = 'MATCH_PICKUP' AND delta = 50", account)).isEqualTo(1);
        assertThat(count("player_daily WHERE account_id = ? AND game_day = ? AND pickup_blue = 50", account,
                noon.atZone(ZoneOffset.UTC).toLocalDate().toString())).isEqualTo(1);
    }

    @Test
    void theExpOfOneLifeIsCapped() throws Exception {
        long account = newPlayer(30, 0, 0);
        events(life(account, UUID.randomUUID(), 1_000_000, 3600, 0, noon));
        assertThat(player("exp", account)).as("battle.exp-cap").isEqualTo(600);
        assertThat(count("player_daily WHERE account_id = ?", account)).as("no gems, no daily row").isZero();
    }

    @Test
    void aQualifiedWinOfAMatchGivesTheWinBonusBesideTheCap() throws Exception {
        long account = newPlayer(30, 0, 0);
        events(finalLife(account, 1_000_000, true, true), finalLife(account, 0, true, false), finalLife(account, 0, false, true),
                finalLife(account, 0, true, null));
        assertThat(player("exp", account)).as("600 of the capped life + 100 for the one qualified win").isEqualTo(700);
    }

    @Test
    void arenaGemsStopAtTheDailyLimitOfTheGameDayOfTheEnd() throws Exception {
        long account = newPlayer(30, 0, 0);
        events(life(account, UUID.randomUUID(), 0, 0, 50, noon), life(account, UUID.randomUUID(), 0, 0, 20, noon.plusSeconds(60)));
        assertThat(wallet(account)).as("250 + the 50 left of 300").isEqualTo("[300, 0]");

        events(life(account, UUID.randomUUID(), 0, 0, 5, noon.plusSeconds(120)));
        assertThat(wallet(account)).as("the limit is reached").isEqualTo("[300, 0]");
        assertThat(count("wallet_tx WHERE account_id = ? AND reason = 'MATCH_PICKUP'", account)).isEqualTo(2);

        events(life(account, UUID.randomUUID(), 0, 0, 5, noon.plusSeconds(24 * 3600)));
        assertThat(wallet(account)).as("the next game day").isEqualTo("[325, 0]");
        events(life(account, UUID.randomUUID(), 0, 0, 5, noon.minusSeconds(24 * 3600)));
        assertThat(wallet(account)).as("a late life of the day before counts there").isEqualTo("[350, 0]");
    }

    @Test
    void theSameLifeTwicePaysOnce() throws Exception {
        long account = newPlayer(30, 0, 0);
        String life = life(account, UUID.randomUUID(), 1600, 0, 4, noon);
        events(life);
        assertThat(events(life, life).getBody().get("done")).hasSize(2);
        assertThat(player("exp", account)).isEqualTo(100);
        assertThat(wallet(account)).isEqualTo("[20, 0]");
    }

    @Test
    void aBannedOrDeletedAccountGetsNothing() throws Exception {
        for (String status : new String[] {"BANNED", "DELETED"}) {
            long account = newPlayer(30, 0, 0);
            events(status(account, status));
            assertThat(events(life(account, UUID.randomUUID(), 2000, 240, 10, noon.plusSeconds(1))).getBody().get("done")).hasSize(1);
            assertThat(player("exp", account)).as(status).isZero();
            assertThat(wallet(account)).as(status).isEqualTo("[0, 0]");
        }
    }

    @Test
    void aNewGradeGivesItsGiftAsWell() throws Exception {
        long account = newPlayer(5, 0, 0);
        events(life(account, UUID.randomUUID(), 16 * 420, 0, 0, noon)); // level 5 needs 420 exp; level 6 is grade 2: 100 blue
        assertThat(player("level", account)).isEqualTo(6);
        assertThat(count("wallet_tx WHERE account_id = ? AND reason = 'LEVEL_REWARD' AND delta = 100", account)).isEqualTo(1);
        assertThat(wallet(account)).isEqualTo("[100, 0]");
    }

    @Test
    void aLifeOlderThanTheInboxRemembersGivesNothing() throws Exception {
        assertThat(environment.getProperty("tanio.purge.rules.inbox.days", Integer.class)).as("the inbox must outlive MAX_AGE")
                .isGreaterThan((int) BattleRewards.MAX_AGE.toDays());
        long account = newPlayer(30, 0, 0);
        Instant old = clock.instant().minus(BattleRewards.MAX_AGE).minusSeconds(60);
        assertThat(events(life(account, UUID.randomUUID(), 2000, 240, 10, old)).getBody().get("done")).hasSize(1);
        assertThat(player("exp", account)).isZero();
        assertThat(wallet(account)).isEqualTo("[0, 0]");

        events(life(account, UUID.randomUUID(), 1600, 0, 0, old.plus(Duration.ofMinutes(2))));
        assertThat(player("exp", account)).as("a day younger").isEqualTo(100);
    }

    @Test
    void aLifeOfAnAccountWithoutAPlayerCreatesIt() throws Exception {
        events(life(251, UUID.randomUUID(), 160, 0, 1, noon));
        assertThat(player("exp", 251)).isEqualTo(10);
        assertThat(wallet(251)).isEqualTo("[5, 0]");
    }

    @Test
    void everyChangeThatOthersSeeSendsTheCardToRanking() throws Exception {
        long account = newPlayer(1, 0, 0);
        assertThat(cards(account)).as("the first card of a new player").hasSize(1);

        events(life(account, UUID.randomUUID(), 0, 0, 10, noon));
        assertThat(cards(account)).as("gems only: nobody sees them").hasSize(1);
        events(life(account, UUID.randomUUID(), 1600, 0, 0, noon));
        assertThat(cards(account)).as("a new level").hasSize(2);
        assertThat(put(account, "/me/nickname", "{'nickname': 'NewName" + account % 1000 + "'}").getStatus()).isEqualTo(200);
        events(status(account, "BANNED"));

        List<String> cards = cards(account);
        assertThat(cards).hasSize(4);
        assertThat(cards.get(1)).contains("\"level\": 2");
        assertThat(cards.get(2)).contains("NewName");
        assertThat(cards.get(3)).contains("\"status\": \"BANNED\"");
        assertThat(db.queryForList("SELECT DISTINCT destination FROM outbox WHERE aggregate_id = ? AND type = 'ProfileChanged'",
                String.class, account)).containsExactlyInAnyOrder("ranking", "lobby");
        assertThat(db.queryForObject("SELECT MAX(JSON_EXTRACT(payload, '$.profileVersion')) FROM outbox WHERE aggregate_id = ?",
                Long.class, account)).isEqualTo(player("profile_version", account));
    }

    @Test
    void aPlayerCreatedInsideAnotherChangeSendsItsCardAlsoIfThatChangeIsUndone() {
        long first = 260;
        long second = 261;
        me.createIfMissing(first);
        assertThatThrownBy(() -> transactions.run(() -> {
            profiles.changeStatus(first, AccountStatus.BANNED, clock.instant()); // locks first and raises its version
            me.createIfMissing(second); // a separate transaction, committed at once
            throw new IllegalStateException("undo");
        })).hasMessage("undo");

        assertThat(cards(second)).as("the first card of the new player").hasSize(1);
        assertThat(cards(first)).as("the ban was undone").hasSize(1);
        assertThat(db.queryForObject("SELECT status FROM player WHERE account_id = ?", String.class, first)).isEqualTo("ACTIVE");
    }

    /** The cards sent to ranking; lobby gets the same ones. */
    private List<String> cards(long account) {
        return db.queryForList("SELECT payload FROM outbox WHERE aggregate_id = ? AND type = 'ProfileChanged' AND destination = 'ranking'"
                + " ORDER BY id", String.class, account);
    }

    private Answer events(String... events) throws Exception {
        return send(MockMvcRequestBuilders.post("/internal/events").header("X-Internal-Token", "test-token"),
                "{'events': [" + String.join(",", events) + "]}");
    }

    private static String life(long account, UUID lifeId, long earned, int activeSeconds, int gems, Instant endedAt) {
        return "{'eventId': '" + lifeId + "', 'type': 'ResultRecorded', 'aggregateId': " + account + ", 'occurredAt': '" + endedAt
                + "', 'payload': {'mode': 'FFA', 'endedAt': '" + endedAt + "', 'score': " + earned + ", 'earned': " + earned
                + ", 'activeSeconds': " + activeSeconds + ", 'kills': 1, 'botKills': 2, 'shapes': 30, 'gems': " + gems
                + ", 'maxLevel': 20, 'endReason': 'KILLED'}}";
    }

    /** The final life of a Domination match (D171): qualified, won (null = a draw). */
    private String finalLife(long account, long earned, boolean qualified, Boolean won) {
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': 'ResultRecorded', 'aggregateId': " + account + ", 'occurredAt': '"
                + noon + "', 'payload': {'mode': 'DOMINATION', 'endedAt': '" + noon + "', 'score': " + earned + ", 'earned': " + earned
                + ", 'activeSeconds': 0, 'kills': 0, 'botKills': 0, 'shapes': 0, 'gems': 0, 'maxLevel': 1, 'endReason': 'MATCH_END',"
                + " 'qualified': " + qualified + ", 'won': " + won + "}}";
    }

    private static String status(long account, String status) {
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': 'AccountStatusChanged', 'aggregateId': " + account
                + ", 'occurredAt': '" + Instant.now() + "', 'payload': {'status': '" + status + "'}}";
    }
}
