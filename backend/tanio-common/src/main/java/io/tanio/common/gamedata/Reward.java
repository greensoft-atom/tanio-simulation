package io.tanio.common.gamedata;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import lombok.Value;

/**
 * What a player gets, in the format of all our tables: {"blue": 30, "red": 5, "exp": 100, "items": [{"code": "MINE",
 * "qty": 1}]}. Every part may be missing. It's used for level gifts and packages, later for quests, boxes and prizes.
 */
@Value
public class Reward {

    public static final Reward NOTHING = new Reward(0, 0, 0, Collections.emptyList());

    private static final List<String> PARTS = Arrays.asList("blue", "red", "exp", "items");
    private static final List<String> ITEM_PARTS = Arrays.asList("code", "qty");
    /** Against typing mistakes, and small enough that no sum of them is too big for a long. */
    private static final long MAX = 1_000_000_000L;

    long blue;
    long red;
    long exp;
    List<Item> items;

    @Value
    public static class Item {
        /** item_def.code */
        String code;
        int qty;
    }

    public static Reward gems(long blue, long red) {
        return new Reward(blue, red, 0, Collections.emptyList());
    }

    public static Reward item(String code, int qty) {
        return new Reward(0, 0, 0, Collections.singletonList(new Item(code, qty)));
    }

    /**
     * Reads the format above. Anything else is refused: a typing mistake must be noticed when the table is read, not
     * when a player gets nothing.
     *
     * @param json null = nothing
     */
    public static Reward read(JsonNode json) {
        if (json == null || json.isNull()) {
            return NOTHING;
        }
        checkParts(json, PARTS);
        List<Item> items = new ArrayList<>();
        for (JsonNode item : json.path("items")) {
            checkParts(item, ITEM_PARTS);
            if (!item.path("code").isTextual()) {
                throw wrong(item, "an item needs a code");
            }
            items.add(new Item(item.get("code").asText(), (int) number(item, "qty", Integer.MAX_VALUE)));
            if (items.get(items.size() - 1).getQty() == 0) {
                throw wrong(item, "an item needs a qty of 1 or more");
            }
        }
        return new Reward(number(json, "blue", MAX), number(json, "red", MAX), number(json, "exp", MAX), Collections.unmodifiableList(items));
    }

    private static long number(JsonNode json, String part, long max) {
        JsonNode value = json.path(part);
        if (value.isMissingNode()) {
            return 0;
        }
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.asLong() <= 0 || value.asLong() > max) {
            throw wrong(json, part + " must be a whole number above 0");
        }
        return value.asLong();
    }

    private static void checkParts(JsonNode json, List<String> allowed) {
        if (!json.isObject()) {
            throw wrong(json, "it must be an object with " + allowed);
        }
        json.fieldNames().forEachRemaining(name -> {
            if (!allowed.contains(name)) {
                throw wrong(json, "'" + name + "' isn't known, only " + allowed);
            }
        });
    }

    private static IllegalStateException wrong(JsonNode json, String reason) {
        return new IllegalStateException("Reward " + json + ": " + reason);
    }
}
