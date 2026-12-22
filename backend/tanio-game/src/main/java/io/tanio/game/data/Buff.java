package io.tanio.game.data;

import lombok.Value;

/** One of the 4 buffs that a tank can choose at battle level 60: gamedata/buffs.json (progression.md §2.4). */
@Value
public class Buff {

    /** The buff id of the protocol: the position in the file. 255 means "no buff". */
    int index;
    String id;
    String name;
    /** Added share per stat: 0.4 = +40 %. Stats that aren't named stay as they are. */
    Stats bonus;
}
