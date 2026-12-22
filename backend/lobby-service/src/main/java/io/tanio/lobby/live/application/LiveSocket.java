package io.tanio.lobby.live.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;

/** What the lobby knows about one open socket. Only SocketService changes it; the fields that the sweep reads are volatile. */
@Getter
final class LiveSocket {

    private final Connection connection;
    private final long accountId;
    private final String sessionId;
    private final String ip;
    private final String clientVersion;
    private final int gameDataVersion;
    private final Instant connectedAt;
    private final long rowId;
    private volatile Instant tokenExpiresAt;
    private volatile Instant lastHeardAt;
    /** Set when the lobby closes it, so the close handler stores this reason and not the one of the client. */
    private volatile CloseCode closedBy;
    private long rateSecond;
    private int rateCount;
    /** Until hello has gone out, the other frames wait in {@link #waiting}, so no push overtakes it. */
    @Getter(AccessLevel.NONE)
    private volatile boolean ready;
    @Getter(AccessLevel.NONE)
    private List<String> waiting = new ArrayList<>();

    LiveSocket(Connection connection, Login login, String ip, String clientVersion, int gameDataVersion, Instant at, long rowId) {
        this.connection = connection;
        this.accountId = login.getAccountId();
        this.sessionId = login.getSessionId();
        this.ip = ip;
        this.clientVersion = clientVersion;
        this.gameDataVersion = gameDataVersion;
        this.connectedAt = at;
        this.rowId = rowId;
        this.tokenExpiresAt = login.getExpiresAt();
        this.lastHeardAt = at;
    }

    String id() {
        return connection.id();
    }

    void heard(Instant at) {
        lastHeardAt = at;
    }

    /** The newest token counts: an older one that arrives late (a retry of the client) changes nothing. */
    void renewed(Instant expiresAt) {
        if (expiresAt.isAfter(tokenExpiresAt)) {
            tokenExpiresAt = expiresAt;
        }
    }

    /**
     * Before hello the frame waits. A presence push that waited carries a whole status: it is still right, or the next push (at most a
     * second later) replaces it.
     */
    void send(String text) {
        if (!ready) {
            synchronized (this) {
                if (!ready) {
                    waiting.add(text);
                    return;
                }
            }
        }
        deliver(text);
    }

    /** hello, then the frames that waited for it, then everything else directly. */
    synchronized void sendFirst(String hello) {
        deliver(hello);
        for (String text : waiting) {
            deliver(text);
        }
        waiting = null;
        ready = true;
    }

    private void deliver(String text) {
        if (!connection.send(text)) {
            close(CloseCode.SLOW);
        }
    }

    /** @return false if this message is one too many in its second */
    synchronized boolean countMessage(Instant at, int perSecond) {
        long second = at.getEpochSecond();
        if (second != rateSecond) {
            rateSecond = second;
            rateCount = 0;
        }
        return ++rateCount <= perSecond;
    }

    void close(CloseCode code) {
        if (closedBy == null) {
            closedBy = code;
        }
        connection.close(code.code(), code.reason());
    }
}
