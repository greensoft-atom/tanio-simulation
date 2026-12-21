package io.tanio.player.shop.application;

import java.util.List;
import lombok.Value;

/** What a player really got, for the window "You received …". */
@Value
public class Received {
    List<ReceivedItem> items;
    /** Ids of gamedata/classes.json. */
    List<String> tankClasses;
    long exp;
    /** Gems from a package and the gifts of new grades together. */
    long blue;
    long red;

    @Value
    public static class ReceivedItem {
        Long itemId;
        int quantity;
        /** How many the player has now. */
        int owned;
    }
}
