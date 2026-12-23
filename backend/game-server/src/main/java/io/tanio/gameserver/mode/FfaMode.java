package io.tanio.gameserver.mode;

import io.tanio.game.data.Mode;
import io.tanio.gameserver.world.World;

/**
 * Free for all: everyone against everyone, respawn at once, no rules of its own (realtime-and-rooms.md §3). Maze too
 * (game-modes.md §11): its walls are part of the world, not of the mode's rules.
 */
public final class FfaMode implements GameMode {

    private final Mode mode;

    public FfaMode(Mode mode) {
        this.mode = mode;
    }

    @Override
    public Mode mode() {
        return mode;
    }

    @Override
    public boolean enemies(int tankA, int tankB) {
        return tankA != tankB;
    }

    @Override
    public void step(World world) {
        // FFA has no rules of its own
    }
}
