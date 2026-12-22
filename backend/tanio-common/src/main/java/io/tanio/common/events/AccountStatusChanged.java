package io.tanio.common.events;

import lombok.Value;

/** identity → player and lobby: the account was banned, unbanned or deleted. Deleted is final. */
@Value
public class AccountStatusChanged {
    AccountStatus status;
}
