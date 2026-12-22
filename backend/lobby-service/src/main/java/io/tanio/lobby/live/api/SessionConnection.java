package io.tanio.lobby.live.api;

import io.tanio.lobby.live.application.Connection;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.SessionLimitExceededException;

/**
 * A socket of Spring as a {@link Connection}. The decorator lets many threads send and keeps what a slow phone hasn't taken yet: more
 * than 256 KB or older than 10 s, and the socket is closed with 1008 (lobby.md §2) instead of filling the memory. Closes go to the
 * session itself: after a limit was hit, the decorator would turn every close code into 4500.
 */
@Slf4j
final class SessionConnection implements Connection {

    static final int SEND_TIME_LIMIT_MS = 10_000;
    static final int SEND_BUFFER_LIMIT = 256 * 1024;

    private final WebSocketSession raw;
    private final WebSocketSession session;

    SessionConnection(WebSocketSession raw) {
        this.raw = raw;
        this.session = new ConcurrentWebSocketSessionDecorator(raw, SEND_TIME_LIMIT_MS, SEND_BUFFER_LIMIT,
                ConcurrentWebSocketSessionDecorator.OverflowStrategy.TERMINATE);
    }

    @Override
    public String id() {
        return session.getId();
    }

    @Override
    public boolean send(String text) {
        if (!session.isOpen()) {
            return true;
        }
        try {
            session.sendMessage(new TextMessage(text));
        } catch (SessionLimitExceededException e) {
            return false;
        } catch (IOException | IllegalStateException e) {
            log.debug("Socket {}: a frame was not sent: {}", session.getId(), e.getMessage()); // it closes, the close handler follows
        }
        return true;
    }

    @Override
    public void close(int code, String reason) {
        try {
            raw.close(new CloseStatus(code, reason));
        } catch (IOException | IllegalStateException e) {
            log.debug("Socket {}: close failed: {}", session.getId(), e.getMessage());
        }
    }
}
