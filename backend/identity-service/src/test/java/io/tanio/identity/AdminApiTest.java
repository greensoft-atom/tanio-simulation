package io.tanio.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.JobRunner;
import io.tanio.test.Answer;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The admin endpoints of docs/backend/administration.md, sections 4.1 and 4.2. */
class AdminApiTest extends ApiTest {

    private static final String REASON = "{'reason': 'ticket 1234'}";

    @Autowired
    private JobRunner jobs;

    @Test
    void onlyAdminsMayEnter() throws Exception {
        User player = newUser();
        assertThat(get("/admin/identity/accounts", null).errorCode()).isEqualTo("AUTH_REQUIRED");
        assertThat(get("/admin/identity/accounts", player.getAccessToken()).errorCode()).isEqualTo("FORBIDDEN");
        assertThat(post(account(player) + "/ban", player.getAccessToken(), REASON).errorCode()).isEqualTo("FORBIDDEN");
    }

    @Test
    void everyChangeNeedsAReason() throws Exception {
        User admin = newAdmin();
        User player = newUser();
        for (String action : new String[] {"/ban", "/unban", "/logout", "/password"}) {
            for (String body : new String[] {"{}", "{'reason': '   '}", "{'reason': 'ab'}"}) {
                assertThat(post(account(player) + action, admin.getAccessToken(), body).errorCode()).isEqualTo("VALIDATION_FAILED");
            }
        }
        assertThat(audit(admin, player)).isEmpty();
    }

    @Test
    void searchAndPages() throws Exception {
        User admin = newAdmin();
        User first = newUser();
        newUser();
        User last = newUser();
        Answer page = get("/admin/identity/accounts?username=USER_&limit=2", admin.getAccessToken());
        assertThat(page.getBody().at("/items/0/id").asLong()).isEqualTo(last.getId());
        assertThat(page.getBody().get("items")).hasSize(2);
        Answer next = get("/admin/identity/accounts?username=user_&limit=2&cursor=" + page.text("nextCursor"), admin.getAccessToken());
        assertThat(next.getBody().at("/items/0/id").asLong()).isEqualTo(first.getId());
        assertThat(get("/admin/identity/accounts?username=" + first.getName(), admin.getAccessToken()).text("items.0.username")).startsWith(first.getName());
        assertThat(get("/admin/identity/accounts?username=u%25r", admin.getAccessToken()).getBody().get("items"))
                .as("% is no letter of a name: nothing, without a query").isEmpty();
        String noUnderscore = "userz" + System.nanoTime() % 1_000_000;
        assertThat(register(noUnderscore).getStatus()).isEqualTo(201);
        assertThat(get("/admin/identity/accounts?username=user_&limit=1", admin.getAccessToken()).text("items.0.username"))
                .as("_ is no wildcard: the newest account, " + noUnderscore + ", isn't found").startsWith("user_");
        Answer other = get("/admin/identity/accounts?username=t%C3%A4nk", admin.getAccessToken());
        assertThat(other.getStatus()).as("not an error of MySQL").isEqualTo(200);
        assertThat(other.getBody().get("items")).isEmpty();
        assertThat(get("/admin/identity/accounts?status=NOTHING", admin.getAccessToken()).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(get("/admin/identity/accounts/999999999", admin.getAccessToken()).errorCode()).isEqualTo("ACCOUNT_NOT_FOUND");
        assertThat(get(account(first), admin.getAccessToken()).getBody().toString()).doesNotContain("$2a$").contains("\"result\":\"OK\"");
    }

    @Test
    void banAndUnban() throws Exception {
        User admin = newAdmin();
        User player = newUser();
        Answer banned = post(account(player) + "/ban", admin.getAccessToken(), REASON);
        assertThat(banned.text("account.status")).isEqualTo("BANNED");
        assertThat(banned.text("bans.0.reason")).isEqualTo("ticket 1234");
        assertThat(banned.getBody().get("sessions")).isEmpty();
        assertThat(refresh(player.getRefreshToken()).errorCode()).isEqualTo("AUTH_REFRESH_INVALID");
        assertThat(login(player.getName(), PASSWORD).errorCode()).isEqualTo("AUTH_BANNED");
        assertThat(get("/admin/identity/accounts?status=BANNED&username=" + player.getName(), admin.getAccessToken()).getBody().get("items")).hasSize(1);
        assertThat(post(account(player) + "/ban", admin.getAccessToken(), REASON).errorCode()).isEqualTo("ACCOUNT_WRONG_STATUS");

        Answer free = post(account(player) + "/unban", admin.getAccessToken(), REASON);
        assertThat(free.text("account.status")).isEqualTo("ACTIVE");
        assertThat(free.getBody().at("/bans/0/liftedBy").asLong()).isEqualTo(admin.getId());
        assertThat(login(player.getName(), PASSWORD).getStatus()).isEqualTo(200);
        assertThat(post(account(player) + "/unban", admin.getAccessToken(), REASON).errorCode()).isEqualTo("ACCOUNT_WRONG_STATUS");

        JsonNode history = audit(admin, player);
        assertThat(history).as("the two refused calls left no row").hasSize(2);
        assertThat(history.at("/0/action").asText()).isEqualTo("ACCOUNT_UNBAN");
        assertThat(history.at("/1/action").asText()).isEqualTo("ACCOUNT_BAN");
        assertThat(history.at("/1/adminId").asLong()).isEqualTo(admin.getId());
        assertThat(history.at("/1/ip").asText()).isEqualTo("127.0.0.1");
    }

    @Test
    void aBanForATimeEndsByItself() throws Exception {
        User admin = newAdmin();
        User player = newUser();
        assertThat(post(account(player) + "/ban", admin.getAccessToken(), "{'reason': 'ticket 1234', 'until': '2020-01-01T00:00:00Z'}").errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(post(account(player) + "/ban", admin.getAccessToken(), "{'reason': 'ticket 1234', 'until': 'tomorrow'}").errorCode())
                .isEqualTo("BAD_REQUEST");
        String until = clock.instant().plus(Duration.ofHours(2)).toString();
        assertThat(post(account(player) + "/ban", admin.getAccessToken(), "{'reason': 'ticket 1234', 'until': '" + until + "'}").getStatus()).isEqualTo(200);
        accounts.endExpiredBans();
        assertThat(login(player.getName(), PASSWORD).errorCode()).isEqualTo("AUTH_BANNED");
        clock.goForward(Duration.ofHours(2));
        assertThat(accounts.endExpiredBans()).isEqualTo(1);
        assertThat(login(player.getName(), PASSWORD).getStatus()).isEqualTo(200);
        assertThat(get(account(player), login(admin.getId(), admin.getName()).getAccessToken()).getBody().at("/bans/0/liftedBy").isNull()).isTrue();
    }

    @Test
    void aBannedPlayerCantChangeThePasswordButCanDeleteTheAccount() throws Exception {
        User admin = newAdmin();
        User player = newUser();
        String until = clock.instant().plus(Duration.ofHours(2)).toString();
        String ban = "{'reason': 'ticket 1235', 'until': '" + until + "'}";
        assertThat(post(account(player) + "/ban", admin.getAccessToken(), ban).getStatus()).isEqualTo(200);
        String change = "{'oldPassword': '" + PASSWORD + "', 'newPassword': 'new-secret-1'}";
        assertThat(post("/auth/password", player.getAccessToken(), change).errorCode()).isEqualTo("AUTH_BANNED");
        assertThat(post("/auth/account/delete", player.getAccessToken(), "{'password': '" + PASSWORD + "'}").getStatus()).isEqualTo(204);
        clock.goForward(Duration.ofHours(2));
        accounts.endExpiredBans();
        assertThat(db.queryForObject("SELECT status FROM account WHERE id = ?", String.class, player.getId())).isEqualTo("DELETED");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ban WHERE account_id = ? AND lifted_at IS NULL", Integer.class, player.getId()))
                .as("so the job doesn't find it every time").isZero();
    }

    @Test
    void logoutEverywhere() throws Exception {
        User admin = newAdmin();
        User phone = newUser();
        User tablet = login(phone.getId(), phone.getName());
        assertThat(get(account(phone), admin.getAccessToken()).getBody().get("sessions")).hasSize(2);
        assertThat(post(account(phone) + "/logout", admin.getAccessToken(), REASON).getBody().get("sessions")).isEmpty();
        assertThat(refresh(phone.getRefreshToken()).errorCode()).isEqualTo("AUTH_REFRESH_INVALID");
        assertThat(refresh(tablet.getRefreshToken()).errorCode()).isEqualTo("AUTH_REFRESH_INVALID");
        assertThat(audit(admin, phone).at("/0/details/devices").asInt()).isEqualTo(2);
    }

    @Test
    void passwordReset() throws Exception {
        User admin = newAdmin();
        User player = newUser();
        for (int i = 0; i < 10; i++) {
            login(player.getName(), "wrong-password");
        }
        assertThat(login(player.getName(), PASSWORD).errorCode()).isEqualTo("AUTH_LOCKED");
        String password = post(account(player) + "/password", admin.getAccessToken(), REASON).text("password");
        assertThat(password).matches("[a-z2-9]{12}");
        assertThat(login(player.getName(), PASSWORD).errorCode()).isEqualTo("AUTH_WRONG_LOGIN");
        assertThat(login(player.getName(), password).getStatus()).as("the lock is gone too").isEqualTo(200);
        assertThat(refresh(player.getRefreshToken()).errorCode()).isEqualTo("AUTH_REFRESH_INVALID");
        assertThat(audit(admin, player).toString()).contains("ACCOUNT_PASSWORD_RESET").doesNotContain(password);
    }

    @Test
    void adminAccountsAreChangedOnlyOnTheServer() throws Exception {
        User admin = newAdmin();
        User other = newAdmin();
        for (String action : new String[] {"/ban", "/password"}) {
            assertThat(post(account(other) + action, admin.getAccessToken(), REASON).errorCode()).isEqualTo("ACCOUNT_IS_ADMIN");
            assertThat(post(account(admin) + action, admin.getAccessToken(), REASON).errorCode()).isEqualTo("ACCOUNT_IS_ADMIN");
        }
        assertThat(refresh(other.getRefreshToken()).getStatus()).isEqualTo(200);
        assertThat(audit(admin, other)).isEmpty();
    }

    @Test
    void withoutTheHistoryRowThereIsNoChange() throws Exception {
        User admin = newAdmin();
        User player = newUser();
        db.execute("ALTER TABLE admin_audit RENAME TO admin_audit_away");
        try {
            assertThat(post(account(player) + "/ban", admin.getAccessToken(), REASON).errorCode()).isEqualTo("INTERNAL_ERROR");
        } finally {
            db.execute("ALTER TABLE admin_audit_away RENAME TO admin_audit");
        }
        assertThat(get(account(player), admin.getAccessToken()).text("account.status")).isEqualTo("ACTIVE");
        assertThat(refresh(player.getRefreshToken()).getStatus()).isEqualTo(200);
    }

    @Test
    void settings() throws Exception {
        User admin = newAdmin();
        assertThat(get("/admin/identity/settings", admin.getAccessToken()).getBody().get("items")).hasSize(2);
        assertThat(setting(admin, "client.min-version", "'0.9.0'").getStatus()).isEqualTo(200);
        assertThat(db.queryForObject("SELECT value FROM setting WHERE name = 'client.min-version'", String.class)).isEqualTo("\"0.9.0\"");
        assertThat(setting(admin, "client.min-version", "2").errorCode()).isEqualTo("SETTING_WRONG_TYPE");
        assertThat(setting(admin, "maintenance", "'yes'").errorCode()).isEqualTo("SETTING_WRONG_TYPE");
        assertThat(setting(admin, "maintenance", "0").getStatus()).isEqualTo(200);
        for (String wrong : new String[] {"2.5", "-1", "3000000000", "'2'", "[2]", "null"}) {
            assertThat(setting(admin, "maintenance", wrong).errorCode()).as(wrong).isEqualTo("SETTING_WRONG_TYPE");
        }
        assertThat(setting(admin, "no.such.setting", "1").errorCode()).isEqualTo("SETTING_NOT_FOUND");
        JsonNode history = get("/admin/identity/audit?targetType=SETTING&targetId=client.min-version", admin.getAccessToken()).getBody().get("items");
        assertThat(history.at("/0/details").toString()).isEqualTo("{\"new\":\"0.9.0\",\"old\":\"1.0.0\"}");
        assertThat(setting(admin, "client.min-version", "'1.0.0'").getStatus()).isEqualTo(200);
    }

    @Test
    void statusShowsJobsAndUndeliveredEvents() throws Exception {
        User admin = newAdmin();
        AtomicInteger runs = new AtomicInteger();
        jobs.run("test-job", Duration.ofMinutes(5), () -> {
            jobs.run("test-job", Duration.ofMinutes(5), () -> "never: " + runs.incrementAndGet());
            return "all fine";
        });
        assertThat(runs).as("the job was locked while it ran").hasValue(0);
        jobs.run("test-broken", Duration.ofMinutes(5), () -> {
            throw new IllegalStateException("no space left");
        });
        db.update("DELETE FROM outbox"); // events of the other tests
        db.update("INSERT INTO outbox (event_id, destination, type, aggregate_id, payload, status, created_at) VALUES"
                + " (UUID_TO_BIN(UUID()), 'player', 'Test', 1, '{}', 'PENDING', NOW(3)), (UUID_TO_BIN(UUID()), 'player', 'Test', 1, '{}', 'DEAD', NOW(3)),"
                + " (UUID_TO_BIN(UUID()), 'lobby', 'Test', 1, '{}', 'SENT', NOW(3))");
        Answer status = get("/admin/identity/status", admin.getAccessToken());
        assertThat(status.text("service")).isEqualTo("identity");
        assertThat(status.getBody().get("jobs").toString()).contains("all fine").contains("FAILED: java.lang.IllegalStateException: no space left");
        assertThat(status.getBody().get("undeliveredEvents")).hasSize(1);
        assertThat(status.text("undeliveredEvents.0.waiting")).isEqualTo("1");
        assertThat(status.text("undeliveredEvents.0.dead")).isEqualTo("1");
        db.update("DELETE FROM outbox");
    }

    private JsonNode audit(User admin, User target) throws Exception {
        return get("/admin/identity/audit?targetType=ACCOUNT&targetId=" + target.getId(), admin.getAccessToken()).getBody().get("items");
    }

    private static String account(User user) {
        return "/admin/identity/accounts/" + user.getId();
    }
}
