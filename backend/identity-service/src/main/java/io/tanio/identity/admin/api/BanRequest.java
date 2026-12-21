package io.tanio.identity.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class BanRequest extends ReasonRequest {

    @Schema(description = "End of the ban in UTC. Leave it out to ban for ever", example = "2030-01-31T00:00:00Z")
    private Instant until;
}
