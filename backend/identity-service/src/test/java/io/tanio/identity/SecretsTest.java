package io.tanio.identity;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.test.Answer;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * With the log level TRACE, Spring writes every request and answer object with its toString(). A developer switches
 * this on one day to find a mistake, and then no password or token may be in the log.
 */
@ExtendWith(OutputCaptureExtension.class)
class SecretsTest extends ApiTest {

    private static final List<String> LOGGERS = Arrays.asList("org.springframework.web", "io.tanio");

    @Autowired
    private LoggingSystem logging;

    @BeforeEach
    void logEverything() {
        LOGGERS.forEach(name -> logging.setLogLevel(name, LogLevel.TRACE));
    }

    @AfterEach
    void logNormally() {
        LOGGERS.forEach(name -> logging.setLogLevel(name, null));
    }

    @Test
    void noPasswordOrTokenIsInTheLog(CapturedOutput log) throws Exception {
        User admin = newAdmin();
        User user = newUser();
        Answer refreshed = refresh(user.getRefreshToken());
        assertThat(login(user.getName(), "a-wrong-password").getStatus()).isEqualTo(401);
        post("/auth/password", refreshed.text("accessToken"), "{'oldPassword': '" + PASSWORD + "', 'newPassword': 'my-new-password'}");
        Answer reset = post("/admin/identity/accounts/" + user.getId() + "/password", admin.getAccessToken(), "{'reason': 'ticket 1234'}");
        String madeByAdmin = reset.getBody().elements().next().asText();
        assertThat(login(user.getName(), madeByAdmin).getStatus()).as("so this is really the password").isEqualTo(200);

        assertThat(log.getAll()).as("the objects are in the log").contains("LoginRequest").contains("LoginTokens");
        assertThat(log.getAll()).doesNotContain(PASSWORD, "a-wrong-password", "my-new-password", madeByAdmin,
                user.getAccessToken(), user.getRefreshToken(), refreshed.text("accessToken"), refreshed.text("refreshToken"));
    }
}
