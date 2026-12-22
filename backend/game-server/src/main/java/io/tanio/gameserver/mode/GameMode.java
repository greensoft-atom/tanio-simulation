package io.tanio.gameserver.mode;

import io.tanio.game.data.Mode;
import io.tanio.gameserver.world.World;

/**
 * The rules that differ between modes (game-modes.md): who is an enemy, and what the mode does in step 11 of the tick. FFA and
 * 2 Teams are built; Tag, Maze and Domination add their own class.
 */
public interface GameMode {

    Mode mode();

    /** Whether things of these two tanks hurt each other. A tank never hurts itself. */
    boolean enemies(int tankA, int tankB);

    /** Step 11 of the tick. */
    void step(World world);

    /** Whether this server has the rules of the mode (game-modes.md: FFA and 2 Teams). */
    static boolean isBuilt(Mode mode) {
        return mode == Mode.FFA || mode == Mode.TEAMS2;
    }

    static GameMode of(Mode mode, World world) {
        if (mode == Mode.FFA) {
            return new FfaMode();
        }
        if (mode == Mode.TEAMS2) {
            return new TeamsMode(mode, world);
        }
        throw new IllegalArgumentException("The mode " + mode + " isn't built yet");
    }
}
