package io.tanio.gameserver.room;

import io.tanio.game.protocol.Codes;
import lombok.Value;

/** The answer to Hello: the room that takes the connection, or why not (game-protocol.md §2, §10). */
@Value
public class Admission {

    /** Null when refused. */
    Room room;
    long accountId;
    /** Null when taken. */
    Codes.Refuse refuse;
    String text;

    static Admission taken(Room room, long accountId) {
        return new Admission(room, accountId, null, null);
    }

    static Admission refused(Codes.Refuse refuse, String text) {
        return new Admission(null, 0, refuse, text);
    }

    public boolean isTaken() {
        return refuse == null;
    }
}
