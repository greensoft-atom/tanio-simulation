package io.tanio.player.shop.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.player.shop.application.LoadoutInfo;
import java.util.List;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** All numbers are ids of items. */
@Getter
@Setter
class LoadoutRequest {

    @Schema(example = "12")
    private Long avatarId;
    @Schema(example = "2")
    private Long cannonShapeId;
    @Schema(example = "62")
    private Long skinId;

    @Schema(description = "Equipment. Always 4, null = empty", example = "[141, 143, null, null]")
    @NotNull
    @Size(min = 4, max = 4, message = "always 4, with null for an empty slot")
    private List<Long> slots;

    LoadoutInfo toLoadout() {
        return new LoadoutInfo(avatarId, cannonShapeId, skinId, slots);
    }
}
