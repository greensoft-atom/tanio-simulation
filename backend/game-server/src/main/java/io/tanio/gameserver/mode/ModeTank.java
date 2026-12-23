package io.tanio.gameserver.mode;

import io.tanio.game.data.TankClass;
import io.tanio.gameserver.world.Tank;
import lombok.Value;

/** A tank of the mode itself (a dominator, game-modes.md §8): the simulation starts its life with this class, level and place. */
@Value
public class ModeTank {
    Tank tank;
    TankClass tankClass;
    int level;
    double x;
    double z;
}
