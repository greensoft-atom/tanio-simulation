package io.tanio.identity;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.GameData;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** What the client asks first, maintenance and the lowest client version (D106). */
class AccessApiTest extends ApiTest {

    @Test
    void theConfigNeedsNoLogin() throws Exception {
        Answer config = get("/config", null);
        assertThat(config.getStatus()).isEqualTo(200);
        assertThat(config.text("minClientVersion")).isEqualTo("1.0.0");
        assertThat(config.text("maintenance")).isEqualTo("false");
        assertThat(config.getBody().get("gameDataVersion").intValue()).as("from the files").isEqualTo(GameData.readVersion());
        assertThat(Duration.between(Instant.parse(config.text("serverTime")), clock.instant())).isLessThan(Duration.ofSeconds(5));
    }

    @Test
    void duringMaintenanceOnlyAdminsComeIn() throws Exception {
        User admin = newAdmin();
        User player = newUser();
        setting(admin, "maintenance", "1");
        try {
            assertThat(get("/config", null).text("maintenance")).isEqualTo("true");
            assertThat(register("user_in_maintenance").errorCode()).isEqualTo("MAINTENANCE");
            assertThat(login(player.getName(), PASSWORD).errorCode()).isEqualTo("MAINTENANCE");
            assertThat(login(player.getName(), PASSWORD).getStatus()).isEqualTo(503);
            assertThat(refresh(player.getRefreshToken()).errorCode()).isEqualTo("MAINTENANCE");
            assertThat(db.queryForObject("SELECT result FROM login_history WHERE account_id = ? ORDER BY id DESC LIMIT 1", String.class,
                    player.getId())).isEqualTo("MAINTENANCE");
            assertThat(login(admin.getName(), PASSWORD).getStatus()).isEqualTo(200);
            assertThat(refresh(admin.getRefreshToken()).getStatus()).isEqualTo(200);
        } finally {
            setting(admin, "maintenance", "0");
        }
        assertThat(refresh(player.getRefreshToken()).getStatus()).as("the refused refresh didn't use the token up").isEqualTo(200);
    }

    @Test
    void anOldClientMustBeUpdated() throws Exception {
        User admin = newAdmin();
        User player = newUser(); // logged in with 1.0.0
        setting(admin, "client.min-version", "'1.2.0'");
        try {
            Answer old = loginWith(player.getName(), PASSWORD, "1.1.9");
            assertThat(old.getStatus()).isEqualTo(426);
            assertThat(old.errorCode()).isEqualTo("CLIENT_TOO_OLD");
            assertThat(refresh(player.getRefreshToken()).errorCode()).as("the version of the login").isEqualTo("CLIENT_TOO_OLD");
            Answer updated = refreshWith(player.getRefreshToken(), "1.2.0");
            assertThat(updated.getStatus()).isEqualTo(200);
            assertThat(refresh(updated.text("refreshToken")).getStatus()).as("the new version is kept").isEqualTo(200);
            assertThat(loginWith(player.getName(), PASSWORD, "1.10.0").getStatus()).isEqualTo(200);
        } finally {
            setting(admin, "client.min-version", "'1.0.0'");
        }
    }
}
