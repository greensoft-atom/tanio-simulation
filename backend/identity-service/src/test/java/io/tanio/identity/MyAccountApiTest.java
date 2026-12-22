package io.tanio.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.test.Answer;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** What a player can see and do with the own account: devices, logins, deleting it (D107). */
class MyAccountApiTest extends ApiTest {

    @Test
    void myDevices() throws Exception {
        User phone = newUser();
        User tablet = login(phone.getId(), phone.getName());
        Answer devices = get("/auth/sessions", phone.getAccessToken());
        assertThat(devices.getBody().get("currentSessionId").asLong()).isEqualTo(sessionOf(phone));
        assertThat(devices.getBody().get("sessions").findValuesAsText("id"))
                .containsExactly(String.valueOf(sessionOf(tablet)), String.valueOf(sessionOf(phone)));

        assertThat(endSession(phone, sessionOf(tablet)).getStatus()).isEqualTo(204);
        assertThat(refresh(tablet.getRefreshToken()).errorCode()).isEqualTo("AUTH_REFRESH_INVALID");
        assertThat(get("/auth/sessions", phone.getAccessToken()).getBody().get("sessions")).hasSize(1);
        assertThat(endSession(phone, sessionOf(tablet)).getStatus()).as("a second time").isEqualTo(204);
        assertThat(db.queryForObject("SELECT revoke_reason FROM auth_session WHERE id = ?", String.class, sessionOf(tablet))).isEqualTo("USER");

        User other = newUser();
        assertThat(endSession(phone, sessionOf(other)).errorCode()).isEqualTo("AUTH_SESSION_NOT_FOUND");
        assertThat(endSession(phone, 99_999_999L).errorCode()).isEqualTo("AUTH_SESSION_NOT_FOUND");
    }

    @Test
    void myLogins() throws Exception {
        User user = newUser();
        assertThat(login(user.getName(), "wrong-password").errorCode()).isEqualTo("AUTH_WRONG_LOGIN");
        JsonNode newest = get("/auth/login-history?limit=1", user.getAccessToken()).getBody();
        assertThat(newest.at("/items/0/result").asText()).isEqualTo("BAD_PASSWORD");
        JsonNode next = get("/auth/login-history?limit=5&cursor=" + newest.get("nextCursor").asLong(), user.getAccessToken()).getBody();
        assertThat(next.get("items").findValuesAsText("result")).containsExactly("OK");
        assertThat(next.at("/items/0/clientVersion").asText()).isEqualTo("1.0.0");
    }

    @Test
    void deleteMyAccount() throws Exception {
        User user = newUser();
        assertThat(delete(user, "wrong-password").errorCode()).isEqualTo("AUTH_WRONG_PASSWORD");
        assertThat(delete(user, PASSWORD).getStatus()).isEqualTo(204);

        assertThat(login(user.getName(), PASSWORD).errorCode()).isEqualTo("AUTH_WRONG_LOGIN");
        assertThat(refresh(user.getRefreshToken()).errorCode()).isEqualTo("AUTH_REFRESH_INVALID");
        assertThat(db.queryForMap("SELECT username, status, deleted_at IS NOT NULL AS deleted FROM account WHERE id = ?", user.getId()))
                .containsEntry("username", "~" + user.getId()).containsEntry("status", "DELETED").containsEntry("deleted", 1L);
        assertThat(count("auth_session WHERE account_id = ?", user.getId())).isZero();
        assertThat(count("login_history WHERE account_id = ?", user.getId())).isZero();
        assertThat(db.queryForObject("SELECT payload FROM outbox WHERE aggregate_id = ? ORDER BY id DESC LIMIT 1", String.class, user.getId()))
                .isEqualTo("{\"status\": \"DELETED\"}");
        assertThat(register(user.getName()).getStatus()).as("the name is free again").isEqualTo(201);

        User admin = newAdmin();
        assertThat(get("/admin/identity/accounts/" + user.getId(), admin.getAccessToken()).text("account.status")).isEqualTo("DELETED");
        assertThat(post("/admin/identity/accounts/" + user.getId() + "/unban", admin.getAccessToken(), "{'reason': 'test'}").errorCode())
                .as("deleted is final").isEqualTo("ACCOUNT_WRONG_STATUS");
    }

    @Test
    void anAdminAccountIsDeletedOnlyOnTheServer() throws Exception {
        User admin = newAdmin();
        assertThat(delete(admin, PASSWORD).errorCode()).isEqualTo("ACCOUNT_IS_ADMIN");
    }

    private Answer endSession(User user, long sessionId) throws Exception {
        return send(HttpMethod.DELETE, "/auth/sessions/" + sessionId, user.getAccessToken(), null);
    }

    private Answer delete(User user, String password) throws Exception {
        return post("/auth/account/delete", user.getAccessToken(), "{'password': '" + password + "'}");
    }
}
