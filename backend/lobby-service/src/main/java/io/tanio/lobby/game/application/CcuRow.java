package io.tanio.lobby.game.application;

import java.time.Instant;
import lombok.Value;

/** One row of ccu_history, read-only. */
@Value
public class CcuRow {
    Instant atMinute;
    String node;
    int players;
    int rooms;
}
