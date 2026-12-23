package io.tanio.lobby.admin.api;

import io.tanio.common.admin.ReasonRequest;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class GuildLeaderRequest extends ReasonRequest {

    @NotNull
    private Long accountId;
}
