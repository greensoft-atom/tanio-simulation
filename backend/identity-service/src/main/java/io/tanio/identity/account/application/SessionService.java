package io.tanio.identity.account.application;

import io.tanio.common.error.ApiException;
import io.tanio.identity.account.domain.Account;
import io.tanio.identity.account.domain.AccountRepository;
import io.tanio.identity.account.domain.AccountStatus;
import io.tanio.identity.account.domain.AuthSession;
import io.tanio.identity.account.domain.AuthSessionRepository;
import io.tanio.identity.account.domain.RevokeReason;
import io.tanio.identity.config.AuthProperties;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What happens to a login session after the login: refresh and logout. */
@Slf4j
@Service
@RequiredArgsConstructor
public class SessionService {

    private final AuthSessionRepository sessions;
    private final AccountRepository accounts;
    private final AccessTokens accessTokens;
    private final AuthProperties properties;
    private final Clock clock;

    /**
     * Gives a new access token and a new refresh token. The role and the status are read again, so a ban or a new role works.
     * A refusal must not undo the changes, because a stolen token ends the session (noRollbackFor).
     */
    @Transactional(noRollbackFor = ApiException.class)
    public LoginTokens refresh(String token) {
        RefreshToken used = RefreshToken.parse(token).orElseThrow(SessionService::loginAgain);
        AuthSession session = sessions.lockById(used.getSessionId()).orElseThrow(SessionService::loginAgain);
        Instant now = clock.instant();
        String secret = RefreshToken.newSecret();
        if (!session.refresh(RefreshToken.hash(used.getSecret()), RefreshToken.hash(secret), now,
                properties.getRefreshRepeatTime(), properties.getRefreshTokenTime())) {
            if (session.getRevokeReason() == RevokeReason.REUSE && now.equals(session.getRevokedAt())) { // only the first time
                log.warn("Session {} of account {}: an old refresh token was used", session.getId(), session.getAccountId());
            }
            throw loginAgain();
        }
        Account account = accounts.findById(session.getAccountId()).orElseThrow(SessionService::loginAgain);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw loginAgain(); // the login then says why
        }
        return accessTokens.create(account.getId(), account.getRole(), session.getId(), secret, now);
    }

    /** Ends one device. A second logout does nothing. */
    @Transactional
    public void logout(Long sessionId) {
        sessions.lockById(sessionId).ifPresent(session -> session.revoke(RevokeReason.LOGOUT, clock.instant()));
    }

    private static ApiException loginAgain() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_REFRESH_INVALID", "The refresh token is wrong, used or expired. Log in again");
    }
}
