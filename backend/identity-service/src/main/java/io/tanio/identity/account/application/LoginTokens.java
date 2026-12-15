package io.tanio.identity.account.application;

import lombok.Value;

@Value
public class LoginTokens {

    String accessToken;
    String refreshToken;
    long expiresIn;
    Long accountId;
}
