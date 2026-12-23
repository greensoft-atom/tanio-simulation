package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tanio.common.data.PurgeJob;
import io.tanio.common.data.Settings;
import io.tanio.common.data.Transactions;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.wallet.application.WalletService;
import io.tanio.player.wallet.domain.Currency;
import io.tanio.player.wallet.domain.WalletReason;
import io.tanio.test.Answer;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.IllegalTransactionStateException;

/** The own profile, and what tanio-common does for this service. */
class PlayerApiTest extends ApiTest {

    @Autowired
    private Settings settings;
    @Autowired
    private Transactions transactions;
    @Autowired
    private PurgeJob purge;
    @Autowired
    private ProfileService profiles;
    @Autowired
    private WalletService wallets;

    @Test
    void theFirstRequestCreatesThePlayerOnce() throws Exception {
        List<Answer> answers = parallel(8, i -> () -> get(1, "/me"));
        String first = answers.get(0).getBody().toString();
        assertThat(first).contains("\"accountId\":1,\"nickname\":\"Tank").contains("\"wallet\":{\"blue\":0,\"red\":0}").contains("\"freeClassChoices\":1");
        for (Answer answer : answers) {
            assertThat(answer.getBody().toString()).isEqualTo(first);
        }
        for (String table : new String[] {"player", "loadout", "player_login_calendar"}) {
            assertThat(count(table + " WHERE account_id = 1")).as(table).isEqualTo(1);
        }
    }

    /** The client calls GET /me first after the login. If it doesn't, all other paths give the same answer. */
    @Test
    void aPlayerThatDoesNotExistIsTheSame404Everywhere() throws Exception {
        for (String path : new String[] {"/me/wallet", "/me/wallet/history", "/me/features"}) {
            assertThat(get(888, path).getStatus()).as(path).isEqualTo(404);
            assertThat(get(888, path).errorCode()).as(path).isEqualTo("PLAYER_NOT_FOUND");
        }
        for (String path : new String[] {"", "/wallet-history"}) {
            assertThat(get(ADMIN, "/admin/player/players/888" + path).errorCode()).as(path).isEqualTo("PLAYER_NOT_FOUND");
        }
        assertThat(post(888, "/me/wallet/convert", "{'redAmount': 1, 'expectedBlue': 10}").errorCode()).isEqualTo("PLAYER_NOT_FOUND");
    }

    /** Somebody changes the table and forgets the Java class: the error must say what is wrong. */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void theReasonIsInTheLogIfAPlayerCannotBeCreated(CapturedOutput log) throws Exception {
        db.execute("ALTER TABLE loadout ADD COLUMN forgotten INT NOT NULL");
        try {
            assertThat(get(889, "/me").errorCode()).isEqualTo("INTERNAL_ERROR");
            assertThat(log.getAll()).contains("Field 'forgotten' doesn't have a default value");
            assertThat(count("player WHERE account_id = 889")).as("all rows or none").isZero();
        } finally {
            db.execute("ALTER TABLE loadout DROP COLUMN forgotten");
        }
    }

    /** A mistake in our code must not become a mistake in the gems of a player. */
    @Test
    void gemsOfAPlayerWhoIsNotLockedCannotChange() throws Exception {
        long account = newPlayer(1, 100, 0);
        assertThatThrownBy(() -> transactions.run(
                () -> wallets.change(profiles.get(account), Currency.BLUE, -5, WalletReason.ADMIN, "1"))).hasMessageContaining("isn't locked");
        assertThatThrownBy(() -> wallets.change(profiles.get(account), Currency.BLUE, -5, WalletReason.ADMIN, "1"))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThat(wallet(account)).isEqualTo("[100, 0]");
        transactions.run(() -> wallets.change(profiles.lock(account), Currency.BLUE, -5, WalletReason.ADMIN, "1"));
        assertThat(wallet(account)).isEqualTo("[95, 0]");
    }

    @Test
    void adminEndpointsOfThisService() throws Exception {
        assertThat(send(MockMvcRequestBuilders.get("/api/v1/me"), null).errorCode()).isEqualTo("AUTH_REQUIRED");
        assertThat(get(1, "/admin/player/status").errorCode()).isEqualTo("FORBIDDEN");
        assertThat(get(ADMIN, "/admin/player/status").text("service")).isEqualTo("player");
        IntSupplier capPct = settings.number("bonus.cap-pct");
        assertThat(capPct.getAsInt()).isEqualTo(25);
        assertThat(put(ADMIN, "/admin/player/settings/bonus.cap-pct", "{'value': 30, 'reason': 'balance test'}").text("updatedBy"))
                .isEqualTo(String.valueOf(ADMIN));
        assertThat(capPct.getAsInt()).as("works at once, without waiting for the cache").isEqualTo(30);
        Answer audit = get(ADMIN, "/admin/player/audit?targetType=SETTING&targetId=bonus.cap-pct");
        assertThat(audit.text("items.0.details.old")).isEqualTo("25");
        assertThat(audit.text("items.0.reason")).isEqualTo("balance test");
    }

    /** The number is asked for when the service starts, so a row that is missing stops the start and not a player. */
    @Test
    void aMissingSettingIsAnErrorAtOnce() {
        assertThatThrownBy(() -> settings.number("no.such-setting")).hasMessageContaining("no.such-setting");
    }

    @Test
    void aBrokenSettingIsNotUsedTheOldOneStays() {
        IntSupplier capPct = settings.number("bonus.cap-pct");
        int before = capPct.getAsInt();
        db.update("UPDATE setting SET value = '\"many\"' WHERE name = 'bonus.cap-pct'");
        try {
            settings.readAgain();
            assertThat(capPct.getAsInt()).isEqualTo(before);
        } finally {
            db.update("UPDATE setting SET value = CAST(? AS JSON) WHERE name = 'bonus.cap-pct'", before);
            settings.readAgain();
        }
    }

    /** Two transactions lock the same two rows in the opposite order: MySQL ends one of them, and it runs again. */
    @Test
    void aDeadlockIsRepeated() throws Exception {
        long a = newPlayer(1, 0, 0);
        long b = newPlayer(1, 0, 0);
        CyclicBarrier bothHaveOne = new CyclicBarrier(2);
        AtomicInteger runs = new AtomicInteger();
        parallel(2, i -> () -> {
            AtomicInteger attempt = new AtomicInteger();
            transactions.run(() -> {
                runs.incrementAndGet();
                addExp(i == 0 ? a : b);
                if (attempt.incrementAndGet() == 1) {
                    await(bothHaveOne);
                }
                addExp(i == 0 ? b : a);
            });
            return null;
        });
        assertThat(runs).hasValue(3);
        assertThat(db.queryForObject("SELECT SUM(total_exp) FROM player WHERE account_id IN (?, ?)", Long.class, a, b)).isEqualTo(4);
    }

    @Test
    void oldRowsAreDeletedAtNight() {
        purge.run(); // what other tests left; the clock may be days ahead after them
        oldGems("MATCH_PICKUP", "old", 36);
        oldGems("MATCH_PICKUP", "new", 34);
        oldGems("PURCHASE", "old", 401);
        oldGems("PURCHASE", "new", 399);
        oldGems("PAYMENT", "old", 4000);
        oldGems("ADMIN", "old", 4000);
        db.update("INSERT INTO player_daily (account_id, game_day) VALUES (5, ?), (5, ?)", daysAgo(62), daysAgo(59));
        db.update("INSERT INTO inventory_tx (account_id, item_def_id, delta, missing, quantity_after, reason, ref_id, created_at)"
                + " VALUES (5, 141, -1, 0, 0, 'BATTLE_USE', 'old', ?), (5, 141, -1, 0, 0, 'BATTLE_USE', 'new', ?)", daysAgo(61), daysAgo(59));
        db.update("INSERT INTO processed_event (event_id, type, processed_at) WITH RECURSIVE n (i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 900)"
                + " SELECT UUID_TO_BIN(UUID()), 'Old', NOW(3) - INTERVAL 15 DAY FROM n");
        db.update("INSERT INTO processed_event (event_id, type, processed_at) WITH RECURSIVE n (i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 900)"
                + " SELECT UUID_TO_BIN(UUID()), 'Old', NOW(3) - INTERVAL 15 DAY FROM n");
        db.update("INSERT INTO reward_box (account_id, source, source_ref, reward, available_from, expires_at, claimed_at, created_at) VALUES"
                + " (5, 'ADMIN', 'claimed', '{}', ?, NULL, ?, ?), (5, 'ADMIN', 'ran-out', '{}', ?, ?, NULL, ?),"
                + " (5, 'ADMIN', 'open', '{}', ?, NULL, NULL, ?), (5, 'ADMIN', 'young', '{}', ?, NULL, ?, ?),"
                + " (5, 'ADMIN', 'young-ran-out', '{}', ?, ?, NULL, ?)",
                daysAgo(91), daysAgo(90), daysAgo(91), daysAgo(91), daysAgo(80), daysAgo(91), daysAgo(91), daysAgo(91),
                daysAgo(89), daysAgo(89), daysAgo(89), daysAgo(10), daysAgo(5), daysAgo(10));
        db.update("INSERT INTO player_quest (account_id, period_key, quest_id) VALUES (5, ?, 1), (5, ?, 1), (5, '-', 1)",
                dayAgo(15), dayAgo(13));
        purge.run();
        assertThat(db.queryForList("SELECT period_key FROM player_quest WHERE account_id = 5 ORDER BY period_key", String.class))
                .as("daily quests 14 days, overall quests forever").containsExactly("-", dayAgo(13));
        assertThat(db.queryForList("SELECT source_ref FROM reward_box WHERE account_id = 5 ORDER BY id", String.class))
                .as("a box that can still be claimed stays, and every box for 90 days").containsExactly("open", "young", "young-ran-out");
        assertThat(db.queryForList("SELECT CONCAT(reason, ' ', ref_id) FROM wallet_tx WHERE account_id = 5 ORDER BY id", String.class))
                .containsExactly("MATCH_PICKUP new", "PURCHASE new", "PAYMENT old", "ADMIN old");
        assertThat(db.queryForList("SELECT ref_id FROM inventory_tx WHERE account_id = 5", String.class)).containsExactly("new");
        assertThat(db.queryForObject("SELECT last_result FROM job_lock WHERE name = 'purge'", String.class)).isEqualTo(
                "Deleted rows: battle-uses 1, daily-counters 1, daily-quests 1, inbox 1800, outbox 0, repeated-requests 0, reward-boxes 2,"
                        + " wallet-others 1, wallet-pickups 1");
    }

    /** Whoever adds a WalletReason must also decide how long its rows are kept (application.yml, tanio.purge.rules). */
    @Test
    void onlyPaymentsAndAdminChangesAreKeptForEver() {
        for (WalletReason reason : WalletReason.values()) {
            db.update("INSERT INTO wallet_tx (account_id, currency, delta, balance_after, reason, ref_id, created_at)"
                    + " VALUES (6, 'BLUE', 5, 5, ?, 'old', NOW(3) - INTERVAL 4000 DAY)", reason.name());
        }
        purge.run();
        assertThat(db.queryForList("SELECT reason FROM wallet_tx WHERE account_id = 6 ORDER BY id", String.class))
                .containsExactly("PAYMENT", "PAYMENT_REVERSAL", "ADMIN");
    }

    private void oldGems(String reason, String refId, int days) {
        db.update("INSERT INTO wallet_tx (account_id, currency, delta, balance_after, reason, ref_id, created_at)"
                + " VALUES (5, 'BLUE', 5, 5, ?, ?, ?)", reason, refId, daysAgo(days));
    }

    /** By the clock of the test: another test may have moved it forward. */
    private Timestamp daysAgo(int days) {
        return Timestamp.from(clock.instant().minus(Duration.ofDays(days)));
    }

    /** A game day as text, like player_quest.period_key. */
    private String dayAgo(int days) {
        return clock.instant().minus(Duration.ofDays(days)).atZone(ZoneOffset.UTC).toLocalDate().toString();
    }

    private void addExp(long account) {
        db.update("UPDATE player SET total_exp = total_exp + 1 WHERE account_id = ?", account);
    }

    private static void await(CyclicBarrier barrier) {
        try {
            barrier.await();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
