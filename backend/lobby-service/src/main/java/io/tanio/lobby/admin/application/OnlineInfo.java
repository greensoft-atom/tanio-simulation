package io.tanio.lobby.admin.application;

import io.tanio.lobby.play.application.PlayService;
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
    /** The rooms kept free for tournament games (D188): held, until, the free rooms of the Guild War nodes, holding back. */
    PlayService.ReserveState roomReserve;

    @Value
    public static class NodeCount {
        int node;
        boolean up;
        int players;
        int bots;
        int rooms;
    }
}
