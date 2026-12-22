package io.tanio.game.protocol;

/** Fixed numbers of the protocol (game-protocol.md). */
public final class Protocol {

    /** The version of this code. The server accepts a range of versions (setting tanio.game.protocol.min-version). */
    public static final int VERSION = 1;
    public static final int TICK_RATE = 20;
    public static final double TICK_SECONDS = 1.0 / TICK_RATE;
    /** Size limits of a packet from the client: the first one carries the ticket. */
    public static final int MAX_FIRST_PACKET = 4096;
    public static final int MAX_PACKET = 1024;
    public static final int MAX_TICKET = 2048;
    public static final int MAX_CLIENT_VERSION = 16;
    /** Strings from the server (names, item codes, texts) are never longer. */
    public static final int MAX_TEXT = 256;
    /** Tick.ackSeq before the first input of a connection was used (−1 as a 16-bit number). */
    public static final int NO_INPUT_YET = 0xFFFF;
    /** "No buff" in SelfState. */
    public static final int NO_BUFF = 255;

    private Protocol() {
    }
}
