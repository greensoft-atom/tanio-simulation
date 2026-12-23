package io.tanio.lobby.guild.api;

import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** An invite, or a new leader. */
@Getter
@Setter
class AccountRequest {

    @NotNull
    private Long accountId;
}
