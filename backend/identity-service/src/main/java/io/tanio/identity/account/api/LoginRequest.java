package io.tanio.identity.account.api;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class LoginRequest {

    @Schema(example = "tank_hero")
    @NotNull
    @Size(max = 64)
    private String username;

    @Schema(example = "secret-123")
    @NotNull
    @Size(max = 64)
    private String password;

    @Schema(example = "1.0.0")
    @NotNull
    @Pattern(regexp = "[0-9A-Za-z._-]{1,20}", message = "1 to 20 characters, for example 1.0.0")
    private String clientVersion;

    @Schema(example = "Pixel 8")
    @Size(max = 100)
    private String deviceInfo;
}
