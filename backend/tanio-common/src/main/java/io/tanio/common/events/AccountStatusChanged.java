package io.tanio.common.events;

import lombok.Value;

/** identity → player: the account was banned or unbanned. */
@Value
public class AccountStatusChanged {
    AccountStatus status;
}
