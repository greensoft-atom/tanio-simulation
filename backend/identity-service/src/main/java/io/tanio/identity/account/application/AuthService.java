package io.tanio.identity.account.application;

import io.tanio.common.data.Transactions;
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

/** Register, login and password change. Checking a password is slow on purpose (BCrypt), so it's never done inside a transaction. */
@Service
public class AuthService {

    private static final EnumSet<LoginResult> WRONG_LOGIN = EnumSet.of(LoginResult.BAD_PASSWORD, LoginResult.UNKNOWN_USER);

    private final AccountRepository accounts;
    private final LoginHistoryRepository history;
    private final LoginRecorder recorder;
    private final AccountEvents events;
    private final Transactions transactions;
    private final PasswordChanger passwordChanger;
    private final AccessTokens accessTokens;
    private final PasswordEncoder passwords;
    private final AuthProperties properties;
    private final Clock clock;
    private final String hashForUnknownUser;

    public AuthService(AccountRepository accounts, LoginHistoryRepository history, LoginRecorder recorder,
            AccountEvents events, Transactions transactions, PasswordChanger passwordChanger,
            AccessTokens accessTokens, PasswordEncoder passwords, AuthProperties properties, Clock clock) {
        this.accounts = accounts;
        this.history = history;
        this.recorder = recorder;
        this.events = events;
        this.transactions = transactions;
        this.passwordChanger = passwordChanger;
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
        String hash = passwords.encode(password);
        try {
            return transactions.run(() -> {
                Account account = accounts.saveAndFlush(Account.register(username, hash, clock.instant()));
                events.registered(account);
                return account.getId();
            });
        } catch (DataIntegrityViolationException e) {
            if (accounts.existsByUsername(username)) {
                throw usernameTaken(); // two requests with the same name at the same moment: the unique key decides
            }
            throw e; // something else is wrong, for example a new column without a value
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

        LoginRecorder.Outcome outcome = transactions.run(
                () -> recorder.record(account == null ? null : account.getId(), passwordOk, client, now));
        switch (outcome.getResult()) {
            case OK:
                return accessTokens.create(
                        outcome.getAccountId(), outcome.getRole(), outcome.getSessionId(), outcome.getRefreshSecret(), now);
            case LOCKED:
                throw locked();
            case BANNED:
                throw new ApiException(HttpStatus.FORBIDDEN, "AUTH_BANNED", "This account is banned");
            default:
                throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_WRONG_LOGIN", "Wrong username or password");
        }
    }

    /** All other devices are logged out, this one stays logged in. */
    public void changePassword(Long accountId, Long sessionId, String oldPassword, String newPassword) {
        String stored = accounts.findById(accountId).orElseThrow(IllegalStateException::new).getPasswordHash();
        String newHash = passwords.matches(oldPassword, stored) ? passwords.encode(newPassword) : null;
        PasswordChanger.Result result = transactions.run(
                () -> passwordChanger.change(accountId, sessionId, stored, newHash, clock.instant()));
        if (result == PasswordChanger.Result.LOCKED) {
            throw locked();
        }
        if (result == PasswordChanger.Result.WRONG_PASSWORD) {
            throw new ApiException(HttpStatus.FORBIDDEN, "AUTH_WRONG_PASSWORD", "The old password is wrong");
        }
    }

    private static ApiException locked() {
        return new ApiException(HttpStatus.LOCKED, "AUTH_LOCKED", "Too many wrong passwords. Try again later");
    }

    private static ApiException usernameTaken() {
        return new ApiException(HttpStatus.CONFLICT, "AUTH_USERNAME_TAKEN", "This username is already taken");
    }
}
