package io.tanio.game.result;

/** Why a match ended (game-modes.md §8, D163). Results and the database keep the name. */
public enum MatchEnd {
    /** the goal of the mode: in Domination a team held every dominator long enough */
    GOAL,
    /** the time limit */
    TIME,
    /** a team had no connected human for too long; the others win */
    FORFEIT,
    /** the game-server stopped (a drain, a stop, an error): nobody wins */
    DRAIN;

    /** @return the reason, or null for an unknown name */
    public static MatchEnd ofName(String name) {
        for (MatchEnd end : values()) {
            if (end.name().equals(name)) {
                return end;
            }
        }
        return null;
    }
}
