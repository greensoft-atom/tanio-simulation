package io.tanio.identity.admin.api;

import lombok.ToString;
import lombok.Value;

@Value
@ToString(exclude = "password")
class PasswordResponse {

    /** Shown only once. The player should change it after the login. */
    String password;
}
