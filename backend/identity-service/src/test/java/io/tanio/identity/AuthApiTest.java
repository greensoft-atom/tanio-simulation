package io.tanio.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

/** Register, login, refresh, logout and password change as a client sees them. */
@EnabledIf("io.tanio.identity.TestDatabase#isAvailable")
class AuthApiTest extends ApiTest {

    @Test
    void registerAndLogin() throws Exception {
        User user = newUser();
        assertThat(user.getAccessToken()).isNotEmpty();
        assertThat(post("/auth/register", null, "{'username': '" + user.getName() + "', 'password': 'other-1234'}").errorCode())
                .isEqualTo("AUTH_USERNAME_TAKEN");
        assertThat(login(user.getName(), "wrong-password").errorCode()).isEqualTo("AUTH_WRONG_LOGIN");
        assertThat(login("no_such_user", PASSWORD).errorCode()).isEqualTo("AUTH_WRONG_LOGIN");
    }

    @Test
    void refreshGivesANewPairAndEveryTokenWorksOnce() throws Exception {
        User user = newUser();
        Answer first = refresh(user.getRefreshToken());
        assertThat(first.getStatus()).isEqualTo(200);
        assertThat(first.text("refreshToken")).isNotEqualTo(user.getRefreshToken());
        assertThat(first.getBody().get("accountId").asLong()).isEqualTo(user.getId());
        assertThat(post("/auth/logout", first.text("accessToken"), null).getStatus()).as("the new access token works").isEqualTo(204);
    }

    @Test
    void aLostAnswerCanBeRepeatedForAShortTime() throws Exception {
        User user = newUser();
        refresh(user.getRefreshToken()); // the phone never gets this answer
        clock.goForward(Duration.ofSeconds(50));
        Answer repeated = refresh(user.getRefreshToken());
        assertThat(repeated.getStatus()).isEqualTo(200);
        assertThat(refresh(repeated.text("refreshToken")).getStatus()).isEqualTo(200);
    }

    @Test
    void anOldTokenEndsTheSession() throws Exception {
        User user = newUser();
        String current = refresh(user.getRefreshToken()).text("refreshToken");
        clock.goForward(Duration.ofSeconds(40));
        current = refresh(user.getRefreshToken()).text("refreshToken"); // a repeat doesn't start the 60 seconds again
        clock.goForward(Duration.ofSeconds(21));
        assertThat(refresh(user.getRefreshToken()).errorCode()).isEqualTo("AUTH_REFRESH_INVALID");
        assertThat(refresh(current).errorCode()).as("the thief's token is dead too").isEqualTo("AUTH_REFRESH_INVALID");
        assertThat(revokeReasons(user)).containsExactly("REUSE");
    }

    @Test
    void aWrongTokenDoesNotEndTheSession() throws Exception {
        User user = newUser();
        String session = user.getRefreshToken().split("\\.")[0];
        String wrongSecret = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
        assertThat(refresh(session + "." + wrongSecret).errorCode()).isEqualTo("AUTH_REFRESH_INVALID");
        assertThat(refresh("999999999." + wrongSecret).errorCode()).isEqualTo("AUTH_REFRESH_INVALID");
        assertThat(refresh("nonsense").errorCode()).isEqualTo("AUTH_REFRESH_INVALID");
        assertThat(refresh(user.getRefreshToken()).getStatus()).isEqualTo(200);
    }

    @Test
    void aSessionEnds30DaysAfterTheLastUse() throws Exception {
        User user = newUser();
        clock.goForward(Duration.ofDays(29));
        String token = refresh(user.getRefreshToken()).text("refreshToken");
        clock.goForward(Duration.ofDays(29));
        token = refresh(token).text("refreshToken");
        clock.goForward(Duration.ofDays(30));
        assertThat(refresh(token).errorCode()).isEqualTo("AUTH_REFRESH_INVALID");
    }

    @Test
    void parallelRefreshesNeverLeaveTwoValidTokens() throws Exception {
        User user = newUser();
        ExecutorService pool = Executors.newFixedThreadPool(6);
        List<Future<Answer>> answers = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            answers.add(pool.submit(() -> refresh(user.getRefreshToken())));
        }
        List<String> tokens = new ArrayList<>();
        for (Future<Answer> answer : answers) {
            assertThat(answer.get().getStatus()).isEqualTo(200);
            tokens.add(answer.get().text("refreshToken"));
        }
        pool.shutdown();
        int valid = 0;
        for (String token : tokens) {
            valid += refresh(token).getStatus() == 200 ? 1 : 0;
        }
        assertThat(valid).isEqualTo(1);
    }

    @Test
    void logoutEndsOnlyThisDevice() throws Exception {
        User phone = newUser();
        User tablet = login(phone.getId(), phone.getName());
        assertThat(post("/auth/logout", phone.getAccessToken(), null).getStatus()).isEqualTo(204);
        assertThat(post("/auth/logout", phone.getAccessToken(), null).getStatus()).as("a second time is fine").isEqualTo(204);
        assertThat(refresh(phone.getRefreshToken()).errorCode()).isEqualTo("AUTH_REFRESH_INVALID");
        assertThat(refresh(tablet.getRefreshToken()).getStatus()).isEqualTo(200);
        assertThat(post("/auth/logout", null, null).errorCode()).isEqualTo("AUTH_REQUIRED");
    }

    @Test
    void changePassword() throws Exception {
        User phone = newUser();
        User tablet = login(phone.getId(), phone.getName());
        assertThat(changePassword(phone, "wrong-password", "new-secret-1").errorCode()).isEqualTo("AUTH_WRONG_PASSWORD");
        assertThat(changePassword(phone, PASSWORD, "short").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(changePassword(phone, PASSWORD, "new-secret-1").getStatus()).isEqualTo(204);
        assertThat(login(phone.getName(), PASSWORD).errorCode()).isEqualTo("AUTH_WRONG_LOGIN");
        assertThat(login(phone.getName(), "new-secret-1").getStatus()).isEqualTo(200);
        assertThat(refresh(phone.getRefreshToken()).getStatus()).as("this device stays logged in").isEqualTo(200);
        assertThat(refresh(tablet.getRefreshToken()).errorCode()).as("the other one doesn't").isEqualTo("AUTH_REFRESH_INVALID");
    }

    @Test
    void theOldPasswordCannotBeGuessedWithAStolenAccessToken() throws Exception {
        User user = newUser();
        for (int i = 0; i < 10; i++) {
            assertThat(changePassword(user, "guess-" + i, "new-secret-1").errorCode()).isEqualTo("AUTH_WRONG_PASSWORD");
        }
        assertThat(changePassword(user, PASSWORD, "new-secret-1").errorCode()).isEqualTo("AUTH_LOCKED");
    }

    private Answer changePassword(User user, String oldPassword, String newPassword) throws Exception {
        return post("/auth/password", user.getAccessToken(), "{'oldPassword': '" + oldPassword + "', 'newPassword': '" + newPassword + "'}");
    }

    private List<String> revokeReasons(User user) {
        return db.queryForList("SELECT revoke_reason FROM auth_session WHERE account_id = ?", String.class, user.getId());
    }
}
