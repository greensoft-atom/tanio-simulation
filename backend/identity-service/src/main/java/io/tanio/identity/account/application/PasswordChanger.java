package io.tanio.identity.account.application;

import io.tanio.identity.account.domain.Account;
import io.tanio.identity.account.domain.AccountRepository;
import io.tanio.identity.account.domain.AuthSessionRepository;
import io.tanio.identity.account.domain.RevokeReason;
import io.tanio.identity.config.AuthProperties;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The database part of a password change by the player. */
@Component
@RequiredArgsConstructor
class PasswordChanger {

    enum Result {
        OK, WRONG_PASSWORD, LOCKED
    }

    private final AccountRepository accounts;
    private final AuthSessionRepository sessions;
    private final AuthProperties properties;

    /**
     * A wrong old password counts like a wrong login, so a stolen access token isn't enough to guess the password.
     *
     * @param checkedHash the stored hash that the old password was compared with
     * @param newHash     null if the old password was wrong
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Result change(Long accountId, Long sessionId, String checkedHash, String newHash, Instant now) {
        Account account = accounts.lockById(accountId).orElseThrow(IllegalStateException::new);
        if (account.isLocked(now)) {
            return Result.LOCKED;
        }
        if (newHash == null || !checkedHash.equals(account.getPasswordHash())) {
            account.loginFailed(now, properties.getMaxFailedLogins(), properties.getLockTime());
            return Result.WRONG_PASSWORD;
        }
        account.changePassword(newHash);
        sessions.revokeAll(accountId, sessionId, RevokeReason.PASSWORD, now);
        return Result.OK;
    }
}
