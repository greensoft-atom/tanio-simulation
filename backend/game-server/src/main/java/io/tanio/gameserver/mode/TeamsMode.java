package io.tanio.gameserver.mode;

import io.tanio.game.data.Mode;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;

/**
 * 2 Teams and 4 Teams (game-modes.md §6, §7, D142, D162): tanks of one team never hurt each other. The bases are rules of the simulation
 * ({@code sim.BaseSystem}), because they end lives.
 */
public final class TeamsMode implements GameMode {

    private final Mode mode;
    private final World world;

    public TeamsMode(Mode mode, World world) {
        this.mode = mode;
        this.world = world;
    }

    @Override
    public Mode mode() {
        return mode;
    }

    /** A tank that left the room has no team any more: its last bullets still hurt everybody but itself. */
    @Override
    public boolean enemies(int tankA, int tankB) {
        if (tankA == tankB) {
            return false;
        }
        Tank a = world.tank(tankA);
        Tank b = world.tank(tankB);
        return a == null || b == null || a.team != b.team;
    }

    @Override
    public void step(World world) {
        // the bases are in sim.BaseSystem
    }
}
