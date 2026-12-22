package io.tanio.lobby.live.application;

import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/** Checks the access token of a socket like every REST call: the public key of identity-service and the expiry (lobby.md §2). */
@Component
@RequiredArgsConstructor
public class SocketLogin {

    private final JwtDecoder tokens;

    /** @return null if the token is missing, wrong or expired */
    public Login check(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        try {
            Jwt jwt = tokens.decode(token);
            if (jwt.getSubject() == null || jwt.getExpiresAt() == null) {
                return null;
            }
            return new Login(Long.parseLong(jwt.getSubject()), jwt.getClaimAsString("sid"), jwt.getExpiresAt());
        } catch (JwtException | NumberFormatException e) {
            return null;
        }
    }
}
