package io.tanio.lobby.game.application;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import lombok.Value;

/** What the lobby knows about a node at this moment. A new object after every poll, so it can be read without locks. */
@Value
public class NodeView {

    GameNode node;
    /** False before the first answer and after {@code down-after} failed polls in a row. */
    boolean up;
    /** Failed polls in a row. */
    int failures;
    /** The last answer; null before the first one. */
    Instant lastSeenAt;
    /** The status of the last answer; null before the first one. Kept while the node is down, for the admin. */
    NodeStatus status;
    /** The same status as the node sent it, with every field, for the admin. */
    JsonNode rawStatus;

    static NodeView unknown(GameNode node) {
        return new NodeView(node, false, 0, null, null, null);
    }

    NodeView answered(NodeApi.StatusReply reply, Instant now) {
        return new NodeView(node, true, 0, now, reply.getStatus(), reply.getRaw());
    }

    NodeView failed(int downAfter) {
        int count = failures + 1;
        return new NodeView(node, up && count < downAfter, count, lastSeenAt, status, rawStatus);
    }
}
