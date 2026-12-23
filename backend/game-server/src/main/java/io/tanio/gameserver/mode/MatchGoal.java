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

    /** The score of a team for ModeState: in Domination the dominators it holds, in Guild War its kills, in Guild Clash its points. */
    int score(int team);

    /** The score that wins the match, for ModeState: in Guild War the kills of the goal, in Guild Clash its points; 0 in Domination. */
    default int goal() {
        return 0;
    }

    /** The dominators of Domination, or the centre of Guild Clash, and who holds each; empty in other modes. */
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

    /** Whether a tie at the time limit goes into the overtime of the mode's file (Guild War by kills, D174). */
    default boolean overtime() {
        return true;
    }

    /** Tag (D176): tanks change their team during a match, so the books keep a player's first team ({@code match.Match}). */
    default boolean changesTeams() {
        return false;
    }
}
