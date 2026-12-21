package io.tanio.common.events;

import lombok.Value;

/** identity → player: the account was banned or unbanned. */
@Value
public class AccountStatusChanged {
    /** ACTIVE, BANNED or DELETED. */
    String status;
}
