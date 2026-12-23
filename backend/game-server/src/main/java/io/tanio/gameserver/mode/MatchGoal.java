package io.tanio.gameserver.mode;

import io.tanio.game.protocol.RoomMessages;
import java.util.List;

/** What a match mode adds to a match room (game-modes.md §8): how a team wins, and its score for ModeState. */
public interface MatchGoal {

    /** A new match begins (or the room waits again): everything of the mode back to the start. */
    void matchStarted();

    /** Whether the match is running; the mode counts its goal only then. */
    void setRunning(boolean running);

    /** While running: the team that reached the goal in this tick, or 0. */
    int winnerNow();

    /** At the time limit: the winner, or 0 for a draw. */
    int winnerAtTime();

    /**
     * The score of a team for ModeState: the dominators it holds in Domination and in the DOMINATION rule set of Guild War (D183), its
     * kills in Guild War by kills, its points in Guild Clash.
     */
    int score(int team);

    /** The score that wins the match, for ModeState: the kills of the goal in Guild War by kills, the points in Guild Clash; else 0. */
    default int goal() {
        return 0;
    }

    /** The dominators of Domination and of Guild War's DOMINATION rule set, or the centre of Guild Clash; empty in other modes. */
    List<RoomMessages.DominatorState> dominators();

    /**
     * Guild Clash (D178): the place of a team at the end of a match won by {@code winner} (0: none), 1 to 4; 0 in modes without
     * places.
     */
    default int place(int team, int winner) {
        return 0;
    }

    /**
     * Guild Clash (D178): the team gave up in the running match (no connected player for forfeitSeconds) and stays out of it. Called
     * in every tick while it is out.
     */
    default void sideOut(int team) {
    }

    /**
     * Whether a tie at the time limit goes into the overtime of the mode's file (D174), in every room of the mode. False: a draw at
     * once, whatever the file says (Domination, Guild Clash, D183).
     */
    default boolean overtime() {
        return true;
    }

    /** Tag (D176): tanks change their team during a match, so the books keep a player's first team ({@code match.Match}). */
    default boolean changesTeams() {
        return false;
    }
}
