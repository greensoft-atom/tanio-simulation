package io.tanio.identity.account.application;

import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.common.events.AccountStatus;
import io.tanio.identity.account.domain.AccountRepository;
import io.tanio.identity.account.domain.AuthSession;
import io.tanio.identity.account.domain.AuthSessionRepository;
import io.tanio.identity.account.domain.RevokeReason;
import io.tanio.identity.config.AuthProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** What happens to a login session after the login: refresh and logout. */
@Slf4j
@Service
@RequiredArgsConstructor
public class SessionService {

    private final AuthSessionRepository sessions;
    private final AccountRepository accounts;
    private final AccessTokens accessTokens;
    private final AuthProperties properties;
    private final Transactions transactions;
    private final Clock clock;

    /** Gives a new access token and a new refresh token. The role and the status are read again, so a ban or a new role works. */
    public LoginTokens refresh(String token) {
        RefreshToken used = RefreshToken.parse(token).orElseThrow(SessionService::loginAgain);
        return transactions.run(() -> exchange(used)).orElseThrow(SessionService::loginAgain);
    }

    /** Empty = refused. An exception here would undo everything, and a stolen token must end the session. */
    private Optional<LoginTokens> exchange(RefreshToken used) {
        AuthSession session = sessions.lockById(used.getSessionId()).orElse(null);
        if (session == null) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        String secret = RefreshToken.newSecret();
        AuthSession.RefreshResult result = session.refresh(RefreshToken.hash(used.getSecret()), RefreshToken.hash(secret), now,
                properties.getRefreshRepeatTime(), properties.getRefreshTokenTime());
        if (result == AuthSession.RefreshResult.STOLEN) {
            log.warn("Session {} of account {}: an old refresh token was used", session.getId(), session.getAccountId());
        }
        if (result != AuthSession.RefreshResult.OK) {
            return Optional.empty();
        }
        return accounts.findById(session.getAccountId())
                .filter(account -> account.getStatus() == AccountStatus.ACTIVE) // otherwise the next login says why
                .map(account -> accessTokens.create(account.getId(), account.getRole(), session.getId(), secret, now));
    }

    /** Ends one device. A second logout does nothing. */
    public void logout(Long sessionId) {
        transactions.run(() -> sessions.lockById(sessionId)
                .ifPresent(session -> session.revoke(RevokeReason.LOGOUT, clock.instant())));
    }

    private static ApiException loginAgain() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_REFRESH_INVALID", "The refresh token is wrong, used or expired. Log in again");
    }
}
