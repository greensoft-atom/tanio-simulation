package io.tanio.identity.account.api;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@ToString(exclude = "password")
class DeleteAccountRequest {

    @Schema(description = "The password again, so a phone that somebody else picks up isn't enough", example = "secret-123")
    @NotNull
    @Size(max = 64)
    private String password;
}
