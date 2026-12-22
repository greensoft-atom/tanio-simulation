package io.tanio.gameserver.room;

/**
 * The connection of one player, as the room sees it. {@code net} implements it with Netty; the room knows no Netty, and tests use
 * a fake. Every method may be called from the room's worker thread.
 */
public interface Connection {

    /** Sends one packet as one binary frame. The bytes are copied, so the array may be reused at once. */
    void send(byte[] packet, int length);

    /** Sends a close frame with this status after what was sent, then closes. */
    void close(int status, String reason);

    /** False while more than 256 KB wait to be sent: the player can't take the data (Kick SLOW). */
    boolean isWritable();

    /** For logs: the address and a number. */
    String describe();
}
