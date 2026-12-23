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

    /** The score of a team for ModeState: in Domination the dominators it holds. */
    int score(int team);

    /** The dominators of Domination and who holds each; empty in other modes. */
    List<RoomMessages.DominatorState> dominators();
}
