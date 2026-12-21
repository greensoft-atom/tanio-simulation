package io.tanio.common.gamedata;

import lombok.Value;

/** One of the 31 tank classes. */
@Value
public class TankClass {

    /** The name in the game client, for example TripleCanon. It's also in item_def.attributes and player_tank_class. */
    String id;
    /** What the player sees: Triple Gun. */
    String name;
    /** 0 = Simple, the start of every life. 1, 2 and 3 are the choices at the battle levels 15, 30 and 45. */
    int tier;
    /** The class that this one is made from. Empty only for Simple. */
    String parent;
}
