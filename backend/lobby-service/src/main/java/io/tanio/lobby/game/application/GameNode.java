package io.tanio.lobby.game.application;

import lombok.Value;

/** A game-server as the settings name it (tanio.game.nodes): its number and its internal address. */
@Value
public class GameNode {

    int id;
    /** For /internal/**, for example http://10.0.0.21:9101. */
    String url;

    /** The WebSocket path for the client; nginx sends it to this node (deploy/nginx/tanio-routes.conf). */
    public String wsPath() {
        return "/ws/game/" + id;
    }

    /** The name in ccu_history. */
    public String name() {
        return "game-" + id;
    }
}
