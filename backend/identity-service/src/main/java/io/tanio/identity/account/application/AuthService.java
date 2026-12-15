package io.tanio.identity.account.application;

import io.tanio.common.error.ApiException;
import io.tanio.identity.account.domain.Account;
import io.tanio.identity.account.domain.AccountRepository;
import io.tanio.identity.account.domain.ClientInfo;
import io.tanio.identity.account.domain.LoginHistoryRepository;
import io.tanio.identity.account.domain.LoginResult;
import io.tanio.identity.config.AuthProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Register and login. Checking a password is slow on purpose (BCrypt), so it's never done inside a transaction. */
@Service
public class AuthService {

    private static final EnumSet<LoginResult> WRONG_LOGIN = EnumSet.of(LoginResult.BAD_PASSWORD, LoginResult.UNKNOWN_USER);

    private final AccountRepository accounts;
    private final LoginHistoryRepository history;
    private final LoginRecorder recorder;
    private final AccessTokens accessTokens;
    private final PasswordEncoder passwords;
    private final AuthProperties properties;
    private final Clock clock;
    private final String hashForUnknownUser;

    public AuthService(AccountRepository accounts, LoginHistoryRepository history, LoginRecorder recorder,
            AccessTokens accessTokens, PasswordEncoder passwords, AuthProperties properties, Clock clock) {
        this.accounts = accounts;
        this.history = history;
        this.recorder = recorder;
        this.accessTokens = accessTokens;
        this.passwords = passwords;
        this.properties = properties;
        this.clock = clock;
        this.hashForUnknownUser = passwords.encode("no such account");
    }

    public Long register(String username, String password) {
        if (accounts.existsByUsername(username)) {
            throw usernameTaken();
        }
        try {
            return accounts.saveAndFlush(Account.register(username, passwords.encode(password), clock.instant())).getId();
        } catch (DataIntegrityViolationException e) {
            throw usernameTaken(); // two requests with the same name at the same moment: the unique key decides
        }
    }

    public LoginTokens login(String username, String password, ClientInfo client) {
        Instant now = clock.instant();
        if (history.countByIpAndCreatedAtAfterAndResultIn(client.getIp(), now.minus(properties.getLockTime()), WRONG_LOGIN)
                >= properties.getMaxFailedLoginsPerIp()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "AUTH_TOO_MANY_ATTEMPTS", "Too many wrong logins. Try again later");
        }
        Account account = accounts.findByUsername(username).orElse(null);
        // An unknown name takes as long as a wrong password, so nobody can find out which names exist.
        boolean passwordOk = passwords.matches(password, account == null ? hashForUnknownUser : account.getPasswordHash());

        LoginRecorder.Outcome outcome = recorder.record(account == null ? null : account.getId(), passwordOk, client, now);
        switch (outcome.getResult()) {
            case OK:
                return new LoginTokens(
                        accessTokens.create(outcome.getAccountId(), outcome.getSessionId(), outcome.getRole(), now),
                        outcome.getRefreshToken(),
                        properties.getAccessTokenTime().getSeconds(),
                        outcome.getAccountId());
            case LOCKED:
                throw new ApiException(HttpStatus.LOCKED, "AUTH_LOCKED", "Too many wrong passwords. Try again later");
            case BANNED:
                throw new ApiException(HttpStatus.FORBIDDEN, "AUTH_BANNED", "This account is banned");
            default:
                throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_WRONG_LOGIN", "Wrong username or password");
        }
    }

    private static ApiException usernameTaken() {
        return new ApiException(HttpStatus.CONFLICT, "AUTH_USERNAME_TAKEN", "This username is already taken");
    }
}
