package io.tanio.identity.account.application;

import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.common.events.AccountStatus;
import io.tanio.identity.account.domain.Account;
import io.tanio.identity.account.domain.AccountRepository;
import io.tanio.identity.account.domain.AuthSession;
import io.tanio.identity.account.domain.AuthSessionRepository;
import io.tanio.identity.account.domain.RevokeReason;
import io.tanio.identity.config.AuthProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** What happens to a login session after the login: refresh, logout, the list of the own devices. */
@Slf4j
@Service
@RequiredArgsConstructor
public class SessionService {

    private final AuthSessionRepository sessions;
    private final AccountRepository accounts;
    private final AccessTokens accessTokens;
    private final AuthProperties properties;
    private final AccessGate gate;
    private final Transactions transactions;
    private final Clock clock;

    /**
     * Gives a new access token and a new refresh token. The role and the status are read again, so a ban or a new role works.
     *
     * @param clientVersion null = the version of the login, or of the last refresh that sent one
     */
    public LoginTokens refresh(String token, String clientVersion) {
        RefreshToken used = RefreshToken.parse(token).orElseThrow(SessionService::loginAgain);
        return transactions.run(() -> exchange(used, clientVersion)).orElseThrow(SessionService::loginAgain);
    }

    /**
     * Empty = refused. A stolen token must end the session, so it returns instead of throwing. The exceptions of the
     * gate come after the exchange and undo it: the client keeps its refresh token and tries again later.
     */
    private Optional<LoginTokens> exchange(RefreshToken used, String clientVersion) {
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
        Account account = accounts.findById(session.getAccountId()).orElseThrow(IllegalStateException::new);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            return Optional.empty(); // the next login says why
        }
        gate.checkOpenFor(account.getRole());
        gate.checkVersion(clientVersion == null ? session.getClientVersion() : clientVersion);
        if (clientVersion != null) {
            session.useClientVersion(clientVersion);
        }
        return Optional.of(accessTokens.create(account.getId(), account.getRole(), session.getId(), secret, now));
    }

    /** Ends one device. A second logout does nothing. */
    public void logout(Long sessionId) {
        transactions.run(() -> sessions.lockById(sessionId)
                .ifPresent(session -> session.revoke(RevokeReason.LOGOUT, clock.instant())));
    }

    /** The devices where the player is logged in now, newest first. */
    public MyDevices myDevices(Long accountId, Long currentSessionId) {
        return new MyDevices(currentSessionId, sessions.findActive(accountId, clock.instant()).stream()
                .map(AccountDetails.Session::of).collect(Collectors.toList()));
    }

    /** Logs out one device of the own account, also this one. A second call does nothing. */
    public void endSession(Long accountId, Long sessionId) {
        transactions.run(() -> {
            AuthSession session = sessions.lockById(sessionId).filter(s -> s.getAccountId().equals(accountId)).orElseThrow(
                    () -> new ApiException(HttpStatus.NOT_FOUND, "AUTH_SESSION_NOT_FOUND", "You have no session with this id"));
            session.revoke(RevokeReason.USER, clock.instant());
        });
    }

    private static ApiException loginAgain() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_REFRESH_INVALID", "The refresh token is wrong, used or expired. Log in again");
    }
}
