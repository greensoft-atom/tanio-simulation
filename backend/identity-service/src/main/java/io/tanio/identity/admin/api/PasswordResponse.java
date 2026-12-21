package io.tanio.identity.admin.api;

import lombok.Value;

@Value
public class PasswordResponse {

    /** Shown only once. The player should change it after the login. */
    String password;
}
