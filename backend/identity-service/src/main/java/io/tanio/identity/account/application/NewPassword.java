package io.tanio.identity.account.application;

import lombok.ToString;
import lombok.Value;

/** A password made by the server. The text is shown once to the admin, the hash is stored. */
@Value
@ToString(exclude = "text")
public class NewPassword {

    String text;
    String hash;
}
