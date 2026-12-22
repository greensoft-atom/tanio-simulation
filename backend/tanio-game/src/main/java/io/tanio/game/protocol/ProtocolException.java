package io.tanio.game.protocol;

/** A packet that breaks the protocol (game-protocol.md §3.1): too short, a broken number, a string that is too long. */
public class ProtocolException extends RuntimeException {

    public ProtocolException(String message) {
        super(message);
    }
}
