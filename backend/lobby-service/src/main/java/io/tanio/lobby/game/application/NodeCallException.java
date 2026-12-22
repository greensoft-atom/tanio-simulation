package io.tanio.lobby.game.application;

/** A game-server didn't answer in time, or answered with something unexpected. */
public class NodeCallException extends RuntimeException {

    public NodeCallException(String message) {
        super(message);
    }

    public NodeCallException(String message, Throwable cause) {
        super(message, cause);
    }
}
