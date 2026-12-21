package io.tanio.player.shop.domain;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.Json;
import io.tanio.common.gamedata.Reward;
import lombok.Value;

/** One thing that a player can get: a checked row of item_def. It never changes after it was built. */
@Value
public class Item {

    Long id;
    ItemCategory category;
    /** The stable name, for example MINE. Rewards use it. */
    String code;
    /** {"en": "Mine", "ko": "지뢰"}. */
    JsonNode name;
    /** What only this category has, or null. The client needs it too, for example for the picture of an avatar. */
    JsonNode attributes;
    /** Player level that buying it needs. */
    int requiredLevel;
    /** A disabled item isn't sold any more. Who has it keeps it. */
    boolean enabled;

    /** Only EXP_BOX, else 0. */
    long exp;
    /** Only TANK_CLASS, else null. */
    String tankClass;
    /** Only PACKAGE, else null. */
    Reward contents;

    static Item of(ItemDef row, Json json) {
        JsonNode name = json.tree(row.getName());
        JsonNode attributes = json.tree(row.getAttributes());
        ItemCategory category = row.getCategory();
        require(name.path("en").isTextual(), row, "needs a name in English: {\"en\": \"…\"}");
        require(row.getRequiredLevel() >= 1, row, "needs a required_level of 1 or more");
        require(row.getStackable() == (category == ItemCategory.EQUIPMENT), row, "stackable is for EQUIPMENT, and only for it");

        long exp = 0;
        String tankClass = null;
        Reward contents = null;
        if (category == ItemCategory.EXP_BOX) {
            exp = attributes == null ? 0 : attributes.path("exp").asLong();
            require(exp > 0, row, "needs attributes like {\"exp\": 500}");
        } else if (category == ItemCategory.TANK_CLASS) {
            tankClass = attributes == null ? null : attributes.path("class").asText(null);
            require(tankClass != null, row, "needs attributes like {\"class\": \"TripleCanon\"}");
        } else if (category == ItemCategory.PACKAGE) {
            contents = Reward.read(attributes);
            require(!contents.equals(Reward.NOTHING), row, "needs attributes like {\"blue\": 100, \"items\": [{\"code\": \"MINE\", \"qty\": 5}]}");
        }
        return new Item(row.getId(), category, row.getCode(), name, attributes, row.getRequiredLevel(), row.getEnabled(), exp, tankClass, contents);
    }

    /** What a player gets for this item. A package is opened at once. */
    public Reward asReward(int quantity) {
        return category == ItemCategory.PACKAGE ? contents : Reward.item(code, quantity);
    }

    private static void require(boolean ok, ItemDef row, String problem) {
        if (!ok) {
            throw new IllegalStateException("item_def: " + row.getCode() + " " + problem);
        }
    }
}
