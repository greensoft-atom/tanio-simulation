package io.tanio.identity.account.api;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.NotNull;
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
}
