package io.tanio.identity.account.application;

import io.tanio.identity.account.domain.Account;
import io.tanio.identity.account.domain.AccountRepository;
import io.tanio.identity.account.domain.AuthSession;
import io.tanio.identity.account.domain.AuthSessionRepository;
import io.tanio.identity.account.domain.ClientInfo;
import io.tanio.identity.account.domain.LoginHistory;
import io.tanio.identity.account.domain.LoginHistoryRepository;
import io.tanio.identity.account.domain.LoginResult;
import io.tanio.identity.account.domain.RevokeReason;
import io.tanio.identity.account.domain.Role;
import io.tanio.identity.config.AuthProperties;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.ToString;
import lombok.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The database part of a login: lock the account, decide, write the history and the session.
 * It returns the result instead of throwing, because wrong attempts must be saved too.
 */
@Component
@RequiredArgsConstructor
class LoginRecorder {

    private final AccountRepository accounts;
    private final AuthSessionRepository sessions;
    private final LoginHistoryRepository history;
    private final AuthProperties properties;
    private final AccessGate gate;

    @Value
    @ToString(exclude = "refreshSecret")
    static class Outcome {
        LoginResult result;
        Long accountId;
        Role role;
        Long sessionId;
        String refreshSecret;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Outcome record(Long accountId, boolean passwordOk, ClientInfo client, Instant now) {
        Account account = accountId == null ? null : accounts.lockById(accountId).orElse(null);
        LoginResult result = decide(account, passwordOk, now);
        if (result == LoginResult.OK && !gate.isOpenFor(account.getRole())) {
            result = LoginResult.MAINTENANCE;
        }
        history.save(LoginHistory.of(accountId, result, client, now));
        if (result == LoginResult.BAD_PASSWORD) {
            account.loginFailed(now, properties.getMaxFailedLogins(), properties.getLockTime());
        }
        if (result != LoginResult.OK) {
            return new Outcome(result, accountId, null, null, null);
        }
        account.loginSucceeded(now);
        String secret = RefreshToken.newSecret();
        AuthSession session = sessions.save(AuthSession.start(
                accountId, RefreshToken.hash(secret), client, now, properties.getRefreshTokenTime()));
        List<AuthSession> active = sessions.findActive(accountId, now); // newest first, under the lock of the account
        active.stream().skip(properties.getMaxSessions()).forEach(old -> old.revoke(RevokeReason.TOO_MANY, now));
        return new Outcome(result, accountId, account.getRole(), session.getId(), secret);
    }

    private static LoginResult decide(Account account, boolean passwordOk, Instant now) {
        if (account == null) {
            return LoginResult.UNKNOWN_USER;
        }
        if (account.isLocked(now)) {
            return LoginResult.LOCKED;
        }
        if (!passwordOk) {
            return LoginResult.BAD_PASSWORD;
        }
        return account.isBanned() ? LoginResult.BANNED : LoginResult.OK;
    }
}
