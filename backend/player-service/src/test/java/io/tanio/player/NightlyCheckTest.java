package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.common.data.NightlyCheck;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The checks of this service (docs/backend/database.md, section 11). Other tests leave wrong rows on purpose, so only own rows count. */
class NightlyCheckTest extends ApiTest {

    @Autowired
    private List<NightlyCheck> checks;

    @Test
    void theChecksOfThisService() {
        assertThat(checks.stream().map(NightlyCheck::name)).containsExactlyInAnyOrder("events", "wallets", "payments", "battle-uses");
    }

    @Test
    void aBalanceWithoutItsHistory() throws Exception {
        long account = newPlayer(1, 0, 0);
        post(ADMIN, "/admin/player/players/" + account + "/gems", UUID.randomUUID().toString(), "{'currency': 'RED', 'amount': 50, 'reason': 'test'}");
        assertThat(problemsOf("wallets", account)).isEmpty();
        db.update("UPDATE wallet SET balance = 70 WHERE account_id = ? AND currency = 'RED'", account);
        assertThat(problemsOf("wallets", account)).hasSize(1).allMatch(p -> p.matches("player \\d+, RED: the balance is 70,"
                + " the history \\(wallet_tx \\d+\\) says 50"));
    }

    @Test
    void anOldHistoryMayBeIncomplete() throws Exception {
        long account = newPlayer(1, 0, 0);
        db.update("UPDATE wallet SET balance = 70 WHERE account_id = ? AND currency = 'BLUE'", account);
        db.update("INSERT INTO wallet_tx (account_id, currency, delta, balance_after, reason, ref_id, created_at)"
                + " VALUES (?, 'BLUE', 5, 5, 'ADMIN', 'old', ?)", account, Timestamp.from(clock.instant().minus(Duration.ofDays(40))));
        assertThat(problemsOf("wallets", account)).as("newer rows, for example pickups, may be deleted already").isEmpty();
    }

    @Test
    void paymentsForAnAdmin() throws Exception {
        long account = newPlayer(1, 0, 0);
        long id = newOrder(account, 1);
        paymentCallback(paymentMessage(id, "tx-check-" + id, "PAID", 99));
        paymentCallback(paymentMessage(77_777_778, "tx-check-unknown", "PAID", 199));
        assertThat(problemsOf("payments", 0)).anyMatch(p -> p.endsWith(" orders wait for an admin: GET /payments/orders?status=REVIEW"))
                .anyMatch(p -> p.matches("message \\d+ of the payment API: UNKNOWN_ORDER, order null"));
    }

    private List<String> problemsOf(String name, long account) {
        NightlyCheck check = checks.stream().filter(c -> c.name().equals(name)).findFirst().orElseThrow(IllegalStateException::new);
        return check.problems().stream().filter(p -> account == 0 || p.startsWith("player " + account + ",")).collect(Collectors.toList());
    }
}
