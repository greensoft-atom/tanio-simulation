package io.tanio.lobby.live.application;

/** The close codes of the lobby socket (lobby.md §2) and the reason stored in presence_session for each. */
public enum CloseCode {
    BAD_MESSAGE(4400, "BAD_MESSAGE"),
    TOKEN_EXPIRED(4401, "TOKEN_EXPIRED"),
    BANNED(4403, "BANNED"),
    SILENT(4408, "SILENT"),
    REPLACED(4409, "REPLACED"),
    ADMIN(4410, "ADMIN"),
    TOO_MANY_MESSAGES(4429, "TOO_MANY_MESSAGES"),
    SLOW(1008, "SLOW"),
    LOBBY_STOP(1001, "LOBBY_STOP");

    private final int code;
    private final String reason;

    CloseCode(int code, String reason) {
        this.code = code;
        this.reason = reason;
    }

    public int code() {
        return code;
    }

    public String reason() {
        return reason;
    }

    /**
     * The reason of a close that the lobby didn't start: 1000 and 1001 by the client, 1009 by Tomcat for a frame over 8 KB (a message
     * that is too big, as 4400), everything else a lost connection.
     */
    static String reasonOfClient(int code) {
        if (code == 1009) {
            return BAD_MESSAGE.reason;
        }
        return code == 1000 || code == 1001 ? "CLIENT" : "LOST";
    }
}
