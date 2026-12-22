package io.tanio.lobby.social.api;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** A friend request by name and tag, or by account id (for example from a room's player list). */
@Getter
@Setter
class NewFriendRequest {

    @Schema(example = "Tank48213")
    @Size(min = 1, max = 32)
    private String nickname;

    @Schema(example = "42")
    @Min(0)
    @Max(9999)
    private Integer tag;

    @Schema(description = "instead of nickname and tag")
    private Long accountId;

    @JsonIgnore
    @AssertTrue(message = "either nickname and tag, or accountId")
    public boolean isOneTarget() {
        return accountId == null ? nickname != null && tag != null : nickname == null && tag == null;
    }
}
