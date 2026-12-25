package io.tanio.identity.account.application;

import io.tanio.identity.account.domain.Account;
import io.tanio.identity.account.domain.AccountRepository;
import io.tanio.identity.account.domain.AuthSessionRepository;
import io.tanio.identity.account.domain.LoginHistoryRepository;
import io.tanio.identity.account.domain.RevokeReason;
import io.tanio.identity.config.AuthProperties;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The database part of what a player does with the own password: change it, or delete the account. The password was
 * checked before the transaction, because BCrypt is slow on purpose.
 */
@Component
@RequiredArgsConstructor
class OwnAccountChanges {

    enum Result {
        OK, WRONG_PASSWORD, LOCKED, BANNED;

        /** What the account itself allows, before the password. A banned player may still delete the account, not change it. */
        static Result of(Account account, Instant now) {
            if (account.isLocked(now)) {
                return LOCKED;
            }
            return account.isBanned() ? BANNED : OK;
        }
    }

    private final AccountRepository accounts;
    private final AuthSessionRepository sessions;
    private final LoginHistoryRepository logins;
    private final AccountEvents events;
    private final AuthProperties properties;

    /**
     * @param checkedHash the stored hash that the old password was compared with
     * @param newHash     null if the old password was wrong
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Result changePassword(Long accountId, Long sessionId, String checkedHash, String newHash, Instant now) {
        Account account = accounts.lockById(accountId).orElseThrow(IllegalStateException::new);
        Result result = Result.of(account, now);
        if (result == Result.OK) {
            result = checkPassword(account, checkedHash, newHash != null, now);
        }
        if (result == Result.OK) {
            account.changePassword(newHash);
            sessions.revokeAll(accountId, sessionId, RevokeReason.PASSWORD, now);
        }
        return result;
    }

    /** Final (D107). The other services learn it through the event. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Result delete(Long accountId, String checkedHash, boolean passwordOk, Instant now) {
        Account account = accounts.lockById(accountId).orElseThrow(IllegalStateException::new);
        Result result = account.isLocked(now) ? Result.LOCKED : checkPassword(account, checkedHash, passwordOk, now);
        if (result == Result.OK) {
            account.delete(now);
            sessions.deleteAllOf(accountId);
            logins.deleteAllOf(accountId); // IP addresses are personal data
            events.statusChanged(account);
        }
        return result;
    }

    /** A wrong password counts like a wrong login, so a stolen access token isn't enough to guess the password. */
    private Result checkPassword(Account account, String checkedHash, boolean passwordOk, Instant now) {
        if (!passwordOk || !checkedHash.equals(account.getPasswordHash())) {
            account.loginFailed(now, properties.getMaxFailedLogins(), properties.getLockTime());
            return Result.WRONG_PASSWORD;
        }
        return Result.OK;
    }
}
