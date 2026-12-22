package io.tanio.lobby.config;

import io.tanio.lobby.live.api.LobbySocket;
import io.tanio.lobby.live.api.SocketHandshake;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * The lobby socket /ws/lobby on the Tomcat of the service (D137). Any origin: the login is the token, not a cookie, so another web
 * page can't use the socket of a player. The path is public in Spring Security; {@link SocketHandshake} checks the token.
 */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class SocketConfig implements WebSocketConfigurer {

    private final LobbySocket socket;
    private final SocketHandshake handshake;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(socket, "/ws/lobby").addInterceptors(handshake).setAllowedOriginPatterns("*");
    }
}
