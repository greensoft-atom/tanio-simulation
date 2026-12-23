package io.tanio.player.admin.api;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import java.time.Instant;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class BoxRequest extends ReasonRequest {

    @Schema(description = "Gems, exp and countable items", example = "{\"blue\": 500, \"exp\": 200}")
    @NotNull
    private JsonNode reward;
    @Schema(description = "Empty = never")
    private Instant expiresAt;
}
