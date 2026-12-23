package io.tanio.game.result;

/**
 * Why a life ended (realtime-and-rooms.md §9). Results and the database keep the name; the protocol sends the code
 * (LifeEnd.reason, game-protocol.md §10).
 */
public enum EndReason {

    /** destroyed by a tank, a bot or a shape */
    KILLED(1),
    /** the player sent Leave */
    LEFT(2),
    /** the connection was lost and not back within 30 s */
    DISCONNECTED(3),
    /** the server ended the connection (Kick) */
    KICKED(4),
    /** the game-server stopped for a deploy */
    DRAIN(5),
    /** the room stopped after an error */
    ROOM_ERROR(6),
    /** a match ended (game-modes.md §8): the final life of every account in the room, with the match part of the result */
    MATCH_END(7),
    /** a match began: the free play of the waiting room ends, every player starts again at level 1 in its base */
    MATCH_START(8);

    private final int code;

    EndReason(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /** @return the reason, or null for an unknown name */
    public static EndReason ofName(String name) {
        for (EndReason reason : values()) {
            if (reason.name().equals(name)) {
                return reason;
            }
        }
        return null;
    }
}
