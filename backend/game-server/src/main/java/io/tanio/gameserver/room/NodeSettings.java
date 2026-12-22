package io.tanio.gameserver.room;

import lombok.Builder;
import lombok.Value;

/** The settings of this game-server node that the rooms need (realtime-and-rooms.md §11), without Spring. */
@Value
@Builder
public class NodeSettings {
    int node;
    int workers;
    int maxRooms;
    int drainMinutes;
    int protocolMinVersion;
    /** A tick of one room that takes longer is logged as WARN. */
    long slowTickNanos;
}
