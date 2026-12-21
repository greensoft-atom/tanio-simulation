package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import io.tanio.common.data.PurgeJob;
import io.tanio.common.data.Settings;
import io.tanio.common.data.Transactions;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

/** The own profile, and what tanio-common does for this service. */
@EnabledIf("io.tanio.player.TestDatabase#isAvailable")
class PlayerApiTest extends ApiTest {

    @Autowired
    private Settings settings;
    @Autowired
    private Transactions transactions;
    @Autowired
    private PurgeJob purge;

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

    @Test
    void adminEndpointsOfThisService() throws Exception {
        assertThat(send(request(HttpMethod.GET, "/api/v1/me"), null).errorCode()).isEqualTo("AUTH_REQUIRED");
        assertThat(get(1, "/admin/player/status").errorCode()).isEqualTo("FORBIDDEN");
        assertThat(get(ADMIN, "/admin/player/status").text("service")).isEqualTo("player");
        assertThat(settings.getInt("bonus.cap-pct")).isEqualTo(25);
        assertThat(send(HttpMethod.PUT, ADMIN, "/admin/player/settings/bonus.cap-pct", null, "{'value': 30, 'reason': 'balance test'}").text("updatedBy"))
                .isEqualTo(String.valueOf(ADMIN));
        assertThat(settings.getInt("bonus.cap-pct")).as("works at once, without waiting for the cache").isEqualTo(30);
        Answer audit = get(ADMIN, "/admin/player/audit?targetType=SETTING&targetId=bonus.cap-pct");
        assertThat(audit.text("items.0.details.old")).isEqualTo("25");
        assertThat(audit.text("items.0.reason")).isEqualTo("balance test");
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
        db.update("INSERT INTO wallet_tx (account_id, currency, delta, balance_after, reason, ref_id, created_at) VALUES"
                + " (5, 'BLUE', 5, 5, 'MATCH_PICKUP', 'old', NOW(3) - INTERVAL 36 DAY), (5, 'BLUE', 5, 5, 'MATCH_PICKUP', 'new', NOW(3) - INTERVAL 34 DAY),"
                + " (5, 'BLUE', 5, 5, 'PURCHASE', 'old', NOW(3) - INTERVAL 401 DAY), (5, 'BLUE', 5, 5, 'PURCHASE', 'new', NOW(3) - INTERVAL 399 DAY),"
                + " (5, 'BLUE', 5, 5, 'PAYMENT', 'old', NOW(3) - INTERVAL 4000 DAY), (5, 'BLUE', 5, 5, 'ADMIN', 'old', NOW(3) - INTERVAL 4000 DAY)");
        db.update("INSERT INTO processed_event (event_id, type, processed_at) WITH RECURSIVE n (i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 900)"
                + " SELECT UUID_TO_BIN(UUID()), 'Old', NOW(3) - INTERVAL 15 DAY FROM n");
        db.update("INSERT INTO processed_event (event_id, type, processed_at) WITH RECURSIVE n (i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 900)"
                + " SELECT UUID_TO_BIN(UUID()), 'Old', NOW(3) - INTERVAL 15 DAY FROM n");
        purge.run();
        assertThat(db.queryForList("SELECT CONCAT(reason, ' ', ref_id) FROM wallet_tx WHERE account_id = 5 ORDER BY id", String.class))
                .containsExactly("MATCH_PICKUP new", "PURCHASE new", "PAYMENT old", "ADMIN old");
        assertThat(db.queryForObject("SELECT last_result FROM job_lock WHERE name = 'purge'", String.class))
                .isEqualTo("Deleted rows: inbox 1800, outbox 0, repeated-requests 0, wallet-others 1, wallet-pickups 1");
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
