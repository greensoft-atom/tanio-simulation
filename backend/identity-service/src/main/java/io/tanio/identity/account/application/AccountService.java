package io.tanio.identity.account.application;

import io.tanio.common.data.LikePattern;
import io.tanio.common.error.ApiException;
import io.tanio.common.web.PageResponse;
import io.tanio.identity.account.domain.Account;
import io.tanio.identity.account.domain.AccountRepository;
import io.tanio.identity.account.domain.AccountStatus;
import io.tanio.identity.account.domain.AuthSessionRepository;
import io.tanio.identity.account.domain.Ban;
import io.tanio.identity.account.domain.BanRepository;
import io.tanio.identity.account.domain.LoginHistoryRepository;
import io.tanio.identity.account.domain.RevokeReason;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Search and change accounts, for the module admin and the timed job. Players use AuthService and SessionService. */
@Service
@RequiredArgsConstructor
public class AccountService {

    private static final SecureRandom RANDOM = new SecureRandom();
    /** Without characters that look alike (0 O, 1 l I), because a password is often read aloud or typed from a picture. */
    private static final String PASSWORD_CHARACTERS = "abcdefghijkmnpqrstuvwxyz23456789";
    private static final int PASSWORD_LENGTH = 12;
    private static final Long NO_SESSION = 0L;

    private final AccountRepository accounts;
    private final AuthSessionRepository sessions;
    private final BanRepository bans;
    private final LoginHistoryRepository logins;
    private final AccountEvents events;
    private final PasswordEncoder passwords;
    private final Clock clock;

    // ---------------------------------------------------------------- read

    /** @param username the beginning of the name, or null; status may be null too */
    public PageResponse<AccountInfo> search(String username, String status, Long cursor, int limit) {
        String name = LikePattern.startingWith(username == null ? null : username.toLowerCase());
        List<AccountInfo> rows = accounts.search(name, status == null ? null : statusOf(status),
                cursor == null ? Long.MAX_VALUE : cursor, PageRequest.of(0, limit + 1)).stream()
                .map(AccountInfo::of)
                .collect(Collectors.toList());
        return PageResponse.of(rows, limit, AccountInfo::getId);
    }

    public AccountDetails details(Long accountId) {
        Account account = accounts.findById(accountId).orElseThrow(AccountService::notFound);
        return new AccountDetails(AccountInfo.of(account),
                sessions.findActive(accountId, clock.instant()).stream().map(AccountDetails.Session::of).collect(Collectors.toList()),
                bans.findByAccountIdOrderByIdDesc(accountId).stream().map(AccountDetails.BanEntry::of).collect(Collectors.toList()),
                logins.findTop20ByAccountIdOrderByCreatedAtDesc(accountId).stream().map(AccountDetails.Login::of).collect(Collectors.toList()));
    }

    // ---------------------------------------------------------------- change. The caller opens the transaction, so that
    // ---------------------------------------------------------------- its row in the admin history belongs to it

    /** @param until null = for ever */
    @Transactional(propagation = Propagation.MANDATORY)
    public void ban(Long accountId, String reason, Instant until, Long adminId) {
        Instant now = clock.instant();
        if (until != null && !until.isAfter(now)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "until: must be in the future");
        }
        Account account = lockForAdmin(accountId, AccountStatus.ACTIVE);
        account.ban();
        events.statusChanged(account);
        bans.save(Ban.create(accountId, reason, until, adminId, now));
        sessions.revokeAll(accountId, NO_SESSION, RevokeReason.BAN, now);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void unban(Long accountId, Long adminId) {
        Account account = lockForAdmin(accountId, AccountStatus.BANNED);
        account.unban();
        events.statusChanged(account);
        bans.findFirstByAccountIdAndLiftedAtIsNullOrderByIdDesc(accountId).ifPresent(ban -> ban.lift(adminId, clock.instant()));
    }

    /** Logs the player out on all devices. @return how many devices were logged in */
    @Transactional(propagation = Propagation.MANDATORY)
    public int logoutEverywhere(Long accountId) {
        accounts.lockById(accountId).orElseThrow(AccountService::notFound);
        return sessions.revokeAll(accountId, NO_SESSION, RevokeReason.ADMIN, clock.instant());
    }

    /** Slow on purpose (BCrypt), so call it before the transaction. */
    public NewPassword randomPassword() {
        String text = RANDOM.ints(PASSWORD_LENGTH, 0, PASSWORD_CHARACTERS.length())
                .mapToObj(i -> String.valueOf(PASSWORD_CHARACTERS.charAt(i)))
                .collect(Collectors.joining());
        return new NewPassword(text, passwords.encode(text));
    }

    /** Also logs the player out on all devices and ends the lock after too many wrong passwords. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void resetPassword(Long accountId, NewPassword password) {
        lockForAdmin(accountId, AccountStatus.ACTIVE, AccountStatus.BANNED).changePassword(password.getHash());
        sessions.revokeAll(accountId, NO_SESSION, RevokeReason.PASSWORD, clock.instant());
    }

    /** @return how many bans ended */
    @Transactional
    public int endExpiredBans() {
        Instant now = clock.instant();
        int ended = 0;
        for (Long accountId : bans.findAccountsWithExpiredBan(now)) {
            Account account = accounts.lockById(accountId).orElseThrow(AccountService::notFound);
            // Read again after the lock: an admin may have lifted the ban or made a new one in the meantime.
            Ban ban = bans.findFirstByAccountIdAndLiftedAtIsNullOrderByIdDesc(accountId).orElse(null);
            if (account.isBanned() && ban != null && ban.isExpired(now)) {
                account.unban();
                events.statusChanged(account);
                ban.lift(null, now);
                ended++;
            }
        }
        return ended;
    }

    /** Admin accounts are changed only on the server. So with a stolen admin login nobody can lock out the other admins. */
    private Account lockForAdmin(Long accountId, AccountStatus... allowed) {
        Account account = accounts.lockById(accountId).orElseThrow(AccountService::notFound);
        if (account.isAdmin()) {
            throw new ApiException(HttpStatus.CONFLICT, "ACCOUNT_IS_ADMIN", "An admin account can only be changed on the server");
        }
        if (!Arrays.asList(allowed).contains(account.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ACCOUNT_WRONG_STATUS", "Not possible, the account is " + account.getStatus());
        }
        return account;
    }

    private static AccountStatus statusOf(String text) {
        try {
            return AccountStatus.valueOf(text);
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "status: one of " + Arrays.toString(AccountStatus.values()));
        }
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "There's no account with this id");
    }
}
