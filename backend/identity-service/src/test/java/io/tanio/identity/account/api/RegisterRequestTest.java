package io.tanio.identity.account.api;

import static org.assertj.core.api.Assertions.assertThat;

import javax.validation.Validation;
import javax.validation.Validator;
import org.junit.jupiter.api.Test;

class RegisterRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void checksNameAndPassword() {
        assertThat(errors("tank_hero", "secret-123")).isZero();
        assertThat(errors("Tank", "secret-123")).isEqualTo(1);       // only lower case
        assertThat(errors("abc", "secret-123")).isEqualTo(1);        // too short
        assertThat(errors("tank_hero", "short")).isEqualTo(1);
        assertThat(errors(null, null)).isEqualTo(2);
    }

    @Test
    void countsTheBytesOfThePassword() {
        assertThat(errors("tank_hero", korean(24))).isZero();        // 72 bytes
        assertThat(errors("tank_hero", korean(25))).isEqualTo(1);    // 75 bytes
    }

    private int errors(String username, String password) {
        RegisterRequest request = new RegisterRequest();
        request.setUsername(username);
        request.setPassword(password);
        return validator.validate(request).size();
    }

    private static String korean(int length) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < length; i++) {
            text.append('한');
        }
        return text.toString();
    }
}
