package io.tanio.player.progression.application;

import java.util.List;
import lombok.Value;

/** The tank classes of a player, read-only. The ids are those of gamedata/classes.json, in the order of the tree. */
@Value
public class TankClassesInfo {
    int freeChoices;
    /** Usable in battle, with the 5 classes that everybody has. */
    List<String> unlocked;
    /** Can be unlocked now, because the parent is unlocked. */
    List<String> available;
}
