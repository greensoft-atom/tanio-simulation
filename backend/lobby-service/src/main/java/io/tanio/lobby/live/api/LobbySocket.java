package io.tanio.lobby.live.api;

import io.tanio.lobby.live.application.Login;
import io.tanio.lobby.live.application.SocketService;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.adapter.NativeWebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * /ws/lobby (lobby.md §2, §3): JSON text frames; the work is done by {@link SocketService}. Binary frames are closed with 1003.
 *
 * <p>Every error is caught here and logged with the session id only: Spring would log the session, whose URI holds the access token.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LobbySocket extends TextWebSocketHandler {

    /** Tomcat closes a bigger frame with 1009; up to it the lobby closes with 4400 above 4 KB. */
    private static final int FRAME_BUFFER = 8 * 1024;
    /**
     * How long one send may block on a phone that takes nothing (Tomcat's default is 20 s). The thread that sends, for example the
     * presence timer, waits at most this long; then the socket fails and closes.
     */
    static final long BLOCKING_SEND_TIMEOUT_MS = 5_000;
    private static final String BLOCKING_SEND_TIMEOUT = "org.apache.tomcat.websocket.BLOCKING_SEND_TIMEOUT";

    private final SocketService service;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        try {
            session.setTextMessageSizeLimit(FRAME_BUFFER);
            limitBlockingSends(session);
            SocketHandshake.Attributes values = SocketHandshake.Attributes.of(session);
            Login login = values.getLogin();
            service.opened(new SessionConnection(session), login, values.getIp(), values.getClientVersion(),
                    values.getGameDataVersion());
        } catch (RuntimeException e) {
            failed(session, "connect", e);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        try {
            service.received(session.getId(), message.getPayload());
        } catch (RuntimeException e) {
            failed(session, "message", e);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        try {
            service.closed(session.getId(), status.getCode());
        } catch (RuntimeException e) {
            log.error("Socket {}: the close failed", session.getId(), e);
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.debug("Socket {}: {}", session.getId(), exception.toString()); // Spring closes it; the close handler follows
    }

    /** A bug or a database that doesn't answer: the phone reconnects (1011). */
    private static void failed(WebSocketSession session, String step, RuntimeException e) {
        log.error("Socket {}: the {} failed", session.getId(), step, e);
        try {
            session.close(CloseStatus.SERVER_ERROR);
        } catch (IOException | IllegalStateException closeFailed) {
            log.debug("Socket {}: close failed: {}", session.getId(), closeFailed.getMessage());
        }
    }

    private static void limitBlockingSends(WebSocketSession session) {
        if (session instanceof NativeWebSocketSession) {
            javax.websocket.Session tomcat = ((NativeWebSocketSession) session).getNativeSession(javax.websocket.Session.class);
            if (tomcat != null) {
                tomcat.getUserProperties().put(BLOCKING_SEND_TIMEOUT, BLOCKING_SEND_TIMEOUT_MS);
            }
        }
    }
}
