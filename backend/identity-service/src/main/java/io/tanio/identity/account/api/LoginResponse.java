package io.tanio.identity.account.api;

import io.tanio.identity.account.application.LoginTokens;
import lombok.Value;

@Value
public class LoginResponse {

    String accessToken;
    String refreshToken;
    /** Seconds until the access token ends. */
    long expiresIn;
    Long accountId;

    static LoginResponse of(LoginTokens tokens) {
        return new LoginResponse(tokens.getAccessToken(), tokens.getRefreshToken(), tokens.getExpiresIn(), tokens.getAccountId());
    }
}
