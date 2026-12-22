package io.tanio.lobby.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class CatalogEntryRequest extends ReasonRequest {

    @Schema(example = "false")
    @NotNull
    private Boolean enabled;
}
