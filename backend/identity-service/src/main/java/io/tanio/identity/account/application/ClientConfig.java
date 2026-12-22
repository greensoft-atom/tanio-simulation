package io.tanio.identity.account.application;

import java.time.Instant;
import lombok.Value;

/** The answer of GET /config: what the client must know before the login. */
@Value
public class ClientConfig {

    /** Older clients must be updated before the login. */
    String minClientVersion;
    /** True: only admins can log in. Show the news, and ask again later. */
    boolean maintenance;
    /** +1 when the rules of the game changed. Then load GET /progression/rules and GET /shop/catalog again. */
    int gameDataVersion;
    /** To show times of the server correctly, also if the clock of the phone is wrong. */
    Instant serverTime;
}
