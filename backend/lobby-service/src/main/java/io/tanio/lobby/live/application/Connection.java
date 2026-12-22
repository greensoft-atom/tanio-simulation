package io.tanio.lobby.live.application;

/**
 * One open lobby socket as this module sees it. The class in the layer api wraps the WebSocket session of Spring, so the rest of the
 * module doesn't know the web. Every method may be called from any thread.
 */
public interface Connection {

    String id();

    /**
     * Queues a text frame.
     *
     * @return false if the phone doesn't take its data (256 KB or 10 s unsent): the caller closes it with 1008
     */
    boolean send(String text);

    /** Idempotent. The close handler of the socket runs afterwards. */
    void close(int code, String reason);
}
