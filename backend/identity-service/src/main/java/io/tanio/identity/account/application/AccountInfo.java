package io.tanio.identity.account.application;

import io.tanio.identity.account.domain.Account;
import io.tanio.identity.account.domain.AccountStatus;
import io.tanio.identity.account.domain.Role;
import java.time.Instant;
import lombok.Value;

/** One account, read-only and without the password hash. */
@Value
public class AccountInfo {

    Long id;
    String username;
    Role role;
    AccountStatus status;
    Instant createdAt;
    Instant lastLoginAt;
    /** Set after too many wrong passwords. */
    Instant lockedUntil;

    static AccountInfo of(Account a) {
        return new AccountInfo(a.getId(), a.getUsername(), a.getRole(), a.getStatus(), a.getCreatedAt(), a.getLastLoginAt(), a.getLockedUntil());
    }
}
