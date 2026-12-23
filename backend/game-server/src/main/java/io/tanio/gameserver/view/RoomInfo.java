package io.tanio.gameserver.view;

import io.tanio.game.protocol.RoomMessages;
import java.util.List;
import lombok.Value;

/** What the Welcome message says about the room (game-protocol.md §5.1). */
@Value
public class RoomInfo {
    String roomId;
    /** Mode.id() */
    int modeId;
    int mapHalfSize;
    long gameDataVersion;
    /** How long a tank waits after a lost connection. */
    int graceSeconds;
    /** The bases of a team mode, in wire units; empty without teams. */
    List<RoomMessages.Welcome.Base> bases;
    /** Maze (D177): the walls, after the Welcome; null in every other mode. */
    RoomMessages.Walls walls;
}
