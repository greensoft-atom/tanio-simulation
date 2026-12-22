package io.tanio.identity.account.api;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class RefreshRequest {

    @Schema(example = "17.Xl0…")
    @NotNull
    @Size(max = 100)
    private String refreshToken;

    @Schema(description = "Send it after an update of the game. Empty = the version of the login", example = "1.0.1")
    @Pattern(regexp = "[0-9A-Za-z._-]{1,20}", message = "1 to 20 characters, for example 1.0.0")
    private String clientVersion;
}
