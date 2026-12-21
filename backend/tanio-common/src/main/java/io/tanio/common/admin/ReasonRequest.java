package io.tanio.common.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** Every admin request that changes something has a reason. Requests with more fields extend this class. */
@Getter
@Setter
public class ReasonRequest {

    @Schema(example = "ticket 1234")
    @NotNull
    @Size(max = 200, message = "at most 200 characters")
    @Pattern(regexp = "(?s)\\s*\\S.+\\S\\s*", message = "at least 3 characters")
    private String reason;
}
