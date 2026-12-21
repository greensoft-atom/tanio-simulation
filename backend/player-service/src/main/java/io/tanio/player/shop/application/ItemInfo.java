package io.tanio.player.shop.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.player.shop.domain.Item;
import io.tanio.player.shop.domain.ItemCategory;
import lombok.Value;

/** One item of the catalog, read-only. */
@Value
public class ItemInfo {
    Long id;
    ItemCategory category;
    String code;
    @Schema(description = "One text per language. English is always there", example = "{\"en\": \"Mine\", \"ko\": \"지뢰\"}")
    JsonNode name;
    @Schema(description = "By category: the exp of a box, the tank class, the picture or style of a look, the contents of a package")
    JsonNode attributes;
    int requiredLevel;
    boolean enabled;

    static ItemInfo of(Item item) {
        return new ItemInfo(item.getId(), item.getCategory(), item.getCode(), item.getName(), item.getAttributes(),
                item.getRequiredLevel(), item.isEnabled());
    }
}
