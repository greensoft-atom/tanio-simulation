package io.tanio.common.admin;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ChangeSettingRequest extends ReasonRequest {

    @Schema(description = "The new value, of the same type as the old one: true, 25, \"1.2.0\"", type = "object", example = "true")
    @NotNull
    private JsonNode value;
}
