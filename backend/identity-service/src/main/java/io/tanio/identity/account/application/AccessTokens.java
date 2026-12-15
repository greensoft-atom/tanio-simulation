package io.tanio.identity.account.application;

import io.tanio.identity.account.domain.Role;
import io.tanio.identity.config.AuthProperties;
import java.time.Instant;
import java.util.Collections;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/** Creates the signed access token (JWT, RS256): sub = account id, sid = login session, roles. */
@Component
@RequiredArgsConstructor
class AccessTokens {

    private final JwtEncoder encoder;
    private final AuthProperties properties;

    String create(Long accountId, Long sessionId, Role role, Instant now) {
        return encoder.encode(JwtEncoderParameters.from(JwtClaimsSet.builder()
                .subject(accountId.toString())
                .claim("sid", sessionId)
                .claim("roles", Collections.singletonList(role.name()))
                .issuedAt(now)
                .expiresAt(now.plus(properties.getAccessTokenTime()))
                .build())).getTokenValue();
    }
}
