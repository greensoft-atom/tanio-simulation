package io.tanio.lobby.admin.application;

import java.util.List;
import java.util.Map;
import lombok.Value;

/** Players with a tank in a game, as the nodes listed them in the last second. */
@Value
public class OnlineInfo {
    int players;
    /** Of them: the connection is lost and the tank waits up to 30 s. */
    int waiting;
    Map<String, Integer> byMode;
    List<NodeCount> byNode;

    @Value
    public static class NodeCount {
        int node;
        boolean up;
        int players;
        int bots;
        int rooms;
    }
}
