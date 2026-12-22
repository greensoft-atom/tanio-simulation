package io.tanio.lobby.admin.application;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import lombok.Value;

/** A game-server: what the lobby knows, and its last status as it came (rooms, workers, spool, switches). */
@Value
public class NodeInfo {
    int node;
    String url;
    String wsPath;
    boolean up;
    /** Failed polls in a row. */
    int failures;
    Instant lastSeenAt;
    JsonNode status;
}
