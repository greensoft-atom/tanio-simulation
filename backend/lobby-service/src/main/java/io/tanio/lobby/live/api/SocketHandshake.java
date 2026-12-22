package io.tanio.lobby.live.api;

import io.tanio.lobby.live.application.Login;
import io.tanio.lobby.live.application.SocketService;
import java.net.InetSocketAddress;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

/**
 * The check before the upgrade (lobby.md §2, steps 2 and 3): /ws/lobby?access_token=…&game_data=…&client=…. A missing or wrong
 * token gets 401, a banned or deleted account 403, a missing game data version 400. nginx doesn't log the query string here.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SocketHandshake implements HandshakeInterceptor {

    private static final String KEY = Attributes.class.getName();

    private final SocketService service;

    /** Errors are caught here: Spring would put the URI, with the token, into the exception and the log. */
    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler,
            Map<String, Object> attributes) {
        try {
            return check(request, response, attributes);
        } catch (RuntimeException e) {
            log.error("Lobby socket: the handshake failed", e);
            response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
            return false;
        }
    }

    private boolean check(ServerHttpRequest request, ServerHttpResponse response, Map<String, Object> attributes) {
        MultiValueMap<String, String> query = UriComponentsBuilder.fromUri(request.getURI()).build().getQueryParams();
        Integer gameData = number(query.getFirst("game_data"));
        if (gameData == null) {
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return false;
        }
        SocketService.Admission admission = service.admit(text(query.getFirst("access_token")));
        if (admission.getLogin() == null) {
            response.setStatusCode(HttpStatus.valueOf(admission.getRefusal()));
            return false;
        }
        InetSocketAddress remote = request.getRemoteAddress();
        String ip = remote == null || remote.getAddress() == null ? "" : remote.getAddress().getHostAddress();
        attributes.put(KEY, new Attributes(admission.getLogin(), ip, printable(text(query.getFirst("client"))), gameData));
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler, Exception exception) {
        // nothing: the socket starts in LobbySocket
    }

    /** A value of the query string; a broken %-escape counts as missing. */
    private static String text(String raw) {
        if (raw == null) {
            return "";
        }
        try {
            return UriUtils.decode(raw, "UTF-8");
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    /** The client version goes into an ASCII column: other characters become '?'. */
    static String printable(String text) {
        StringBuilder result = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            result.append(c >= 0x20 && c < 0x7f ? c : '?');
        }
        return result.toString();
    }

    private static Integer number(String raw) {
        try {
            int value = Integer.parseInt(text(raw));
            return value >= 1 ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** What the handshake found out, kept with the socket of Spring. */
    @Value
    static class Attributes {
        Login login;
        String ip;
        String clientVersion;
        int gameDataVersion;

        static Attributes of(WebSocketSession session) {
            return (Attributes) session.getAttributes().get(KEY);
        }
    }
}
