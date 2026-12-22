package io.tanio.gameserver.view;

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
}
