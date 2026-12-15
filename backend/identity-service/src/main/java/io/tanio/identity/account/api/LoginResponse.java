package io.tanio.identity.account.api;

import lombok.Value;

@Value
public class LoginResponse {

    String accessToken;
    String refreshToken;
    /** Seconds until the access token ends. */
    long expiresIn;
    Long accountId;
}
