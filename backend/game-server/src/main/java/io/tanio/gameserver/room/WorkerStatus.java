package io.tanio.gameserver.room;

import lombok.Value;

/** One room worker in GET /internal/status. */
@Value
public class WorkerStatus {
    int number;
    int rooms;
    int tanks;
    /** p99 of one round over all its rooms, in ms; above 50 ms the rooms run slower. */
    double tickP99Ms;
}
