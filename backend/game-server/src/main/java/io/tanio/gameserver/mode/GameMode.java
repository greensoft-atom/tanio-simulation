package io.tanio.gameserver.mode;

import io.tanio.game.data.Mode;
import io.tanio.game.data.RuleSet;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.Collections;
import java.util.List;

/**
 * The rules that differ between modes (game-modes.md): who is an enemy, and what the mode does in step 11 of the tick. Every mode
 * is built: FFA and Maze in one class (the walls are in the world), 2 Teams and 4 Teams in one, and Tag, Domination, Guild War and
 * Guild Clash in their own.
 */
public interface GameMode {

    Mode mode();

    /** Whether things of these two tanks hurt each other. A tank never hurts itself. */
    boolean enemies(int tankA, int tankB);

    /** Step 11 of the tick. */
    void step(World world);

    /**
     * A new room, after its shapes and gems: the tanks of the mode itself (the dominators of Domination), already in the world with
     * their profile and team. The simulation starts their lives with the class, level and place of each.
     */
    default List<ModeTank> newTanks() {
        return Collections.emptyList();
    }

    /** A tank took damage from another tank (attacker null: none). */
    default void tankHit(Tank victim, Tank attacker, double amount) {
    }

    /** At 0 health: true if the mode keeps the tank alive (a dominator changes hands); else the tank dies. */
    default boolean keepsAlive(Tank victim, Tank killer) {
        return false;
    }

    /** Whether this server has the rules of the mode (game-modes.md: every mode of Mode). */
    static boolean isBuilt(Mode mode) {
        return mode == Mode.FFA || mode == Mode.TEAMS2 || mode == Mode.TEAMS4 || mode == Mode.TAG || mode == Mode.MAZE
                || mode == Mode.DOMINATION || mode == Mode.GUILD_WAR || mode == Mode.GUILD_CLASH;
    }

    /** An open mode (every mode but the guild modes). */
    static GameMode of(Mode mode, World world) {
        return of(mode, world, 0, null);
    }

    /**
     * @param starters a guild mode (D174): the starters of the larger side of its lineup; 0 for every other mode
     * @param ruleSet a guild mode: the rule set of its lineup (D183); null for every other mode
     */
    static GameMode of(Mode mode, World world, int starters, RuleSet ruleSet) {
        if (mode.isClosed() != (starters > 0) || mode.isClosed() != (ruleSet != null) || ruleSet != null && !ruleSet.fits(mode)) {
            throw new IllegalArgumentException("A room of " + mode + (mode.isClosed() ? " needs a lineup with a rule set of the mode"
                    : " has no lineup"));
        }
        if (mode == Mode.GUILD_WAR && ruleSet == RuleSet.DOMINATION) {
            return new DominationMode(world, Mode.GUILD_WAR); // the dominators of guild-war.json, no overtime
        }
        if (mode == Mode.GUILD_WAR) {
            return new GuildWarMode(world, starters);
        }
        if (mode == Mode.GUILD_CLASH) {
            return new GuildClashMode(world);
        }
        if (mode == Mode.FFA || mode == Mode.MAZE) {
            return new FfaMode(mode); // the walls of Maze are in the world (World.walls)
        }
        if (mode == Mode.TEAMS2 || mode == Mode.TEAMS4) {
            return new TeamsMode(mode, world);
        }
        if (mode == Mode.TAG) {
            return new TagMode(world);
        }
        if (mode == Mode.DOMINATION) {
            return new DominationMode(world);
        }
        throw new IllegalArgumentException("The mode " + mode + " isn't built yet");
    }
}
