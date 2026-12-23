package io.tanio.game.data;

/**
 * How a guild match is won (guild-battles.md §2, D174, D178, D183), on the lineup of its room. Guild War has two: KILLS (the first
 * side to the kill goal, overtime after a tie) and DOMINATION (three dominators, the Domination rules, no overtime; only for
 * challenges and tournaments). Guild Clash has its own.
 */
public enum RuleSet {
    KILLS,
    DOMINATION,
    CLASH;

    /** The rule set of a lineup without one. */
    public static RuleSet defaultOf(Mode mode) {
        return mode == Mode.GUILD_CLASH ? CLASH : KILLS;
    }

    /** Whether a room of the mode can play by it. */
    public boolean fits(Mode mode) {
        return mode == Mode.GUILD_CLASH ? this == CLASH : mode == Mode.GUILD_WAR && this != CLASH;
    }
}
