package io.tanio.game.data;

import java.util.List;
import lombok.Value;

/** One of the 31 tank classes, a row of gamedata/classes.json (tank-classes.md §3). */
@Value
public class TankClass {

    /** The class id of the protocol (0–30): the position in the file. */
    int index;
    /** The name in the game client, for example TripleCanon. It's also in item_def.attributes and player_tank_class. */
    String id;
    /** What the player sees: Triple Gun. */
    String name;
    /** 0 = Simple, the start of every life. 1, 2 and 3 are the choices at the battle levels 15, 30 and 45. */
    int tier;
    /** The class that this one is made from. Null only for Simple. */
    String parent;
    Cannon cannon;
    Stats base;
    /** What one skill point adds. */
    Stats perPoint;
    /** Backward push of the tank per volley in u/s, split over the barrels ("shootForce" in the client). */
    double recoil;
    /** Camera angle of the client in degrees. */
    double fov;
    /** How much more the class sees than normal: the view box and the bullet range grow with it (tank-classes.md §8). */
    double viewFactor;
    /** In barrel order: the bullets of a volley get their ids in this order. Drone classes have them only for the picture. */
    List<Barrel> barrels;
    /** Only for {@link Cannon#DRONES}, otherwise null. */
    DroneSet drones;
}
