package io.tanio.identity.account.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.nio.charset.StandardCharsets;
import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class RegisterRequest {

    @Schema(example = "tank_hero")
    @NotNull
    @Pattern(regexp = "[a-z0-9_]{4,20}", message = "4 to 20 characters: a-z, 0-9 and _")
    private String username;

    @Schema(example = "secret-123")
    @NotNull
    @Size(min = 8, max = 64, message = "8 to 64 characters")
    private String password;

    @Schema(hidden = true)
    @AssertTrue(message = "the password is too long (at most 72 bytes)")
    boolean isPasswordShortEnough() {
        return shortEnough(password);
    }

    /** BCrypt ignores everything after 72 bytes. A Korean character has 3 bytes. */
    static boolean shortEnough(String password) {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
