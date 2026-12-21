package io.tanio.identity.account.application;

import lombok.ToString;
import lombok.Value;

/** The answer of login and refresh. */
@Value
@ToString(exclude = {"accessToken", "refreshToken"})
public class LoginTokens {

    String accessToken;
    String refreshToken;
    /** Seconds until the access token ends. */
    long expiresIn;
    Long accountId;
}
