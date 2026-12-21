package io.tanio.identity.account.api;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class ChangePasswordRequest {

    @Schema(example = "secret-123")
    @NotNull
    @Size(max = 64)
    private String oldPassword;

    @Schema(example = "new-secret-123")
    @NotNull
    @Size(min = 8, max = 64, message = "8 to 64 characters")
    private String newPassword;

    @Schema(hidden = true)
    @AssertTrue(message = "the password is too long (at most 72 bytes)")
    boolean isPasswordShortEnough() {
        return RegisterRequest.shortEnough(newPassword);
    }
}
