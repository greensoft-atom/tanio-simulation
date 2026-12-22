package io.tanio.gameserver.mode;

import io.tanio.game.data.Mode;
import io.tanio.gameserver.world.World;

/** Free for all: everyone against everyone, respawn at once, no rules of its own (realtime-and-rooms.md §3). */
public final class FfaMode implements GameMode {

    @Override
    public Mode mode() {
        return Mode.FFA;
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
