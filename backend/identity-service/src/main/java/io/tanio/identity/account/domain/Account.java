package io.tanio.identity.account.domain;

import io.tanio.common.events.AccountStatus;
import java.time.Duration;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One login. The nickname isn't here: it belongs to player-service (D73). */
@Entity
@Table(name = "account")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String username;
    private String passwordHash;
    @Enumerated(EnumType.STRING)
    private Role role;
    @Enumerated(EnumType.STRING)
    private AccountStatus status;
    private Integer failedLogins;
    private Instant failedSince;
    private Instant lockedUntil;
    private Instant createdAt;
    private Instant lastLoginAt;
    private Instant deletedAt;

    public static Account register(String username, String passwordHash, Instant now) {
        Account account = new Account();
        account.username = username;
        account.passwordHash = passwordHash;
        account.role = Role.PLAYER;
        account.status = AccountStatus.ACTIVE;
        account.failedLogins = 0;
        account.createdAt = now;
        return account;
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    public boolean isBanned() {
        return status == AccountStatus.BANNED;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public void ban() {
        status = AccountStatus.BANNED;
    }

    public void unban() {
        status = AccountStatus.ACTIVE;
    }

    /** Also ends the lock after too many wrong passwords. */
    public void changePassword(String newPasswordHash) {
        passwordHash = newPasswordHash;
        failedLogins = 0;
        failedSince = null;
        lockedUntil = null;
    }

    /**
     * Deleted by the player (D107): final. The username is free again, and no password fits any more. The row stays,
     * because the account id is used in all services.
     */
    public void delete(Instant now) {
        username = "~" + id;
        passwordHash = "-";
        status = AccountStatus.DELETED;
        deletedAt = now;
        failedLogins = 0;
        failedSince = null;
        lockedUntil = null;
    }

    /** Counts wrong passwords inside one time window. Too many of them lock the login for the same time. */
    public void loginFailed(Instant now, int maxFailures, Duration window) {
        if (failedSince == null || !now.isBefore(failedSince.plus(window))) {
            failedSince = now;
            failedLogins = 0;
        }
        failedLogins++;
        if (failedLogins >= maxFailures) {
            lockedUntil = now.plus(window);
            failedSince = null;
            failedLogins = 0;
        }
    }

    public void loginSucceeded(Instant now) {
        failedLogins = 0;
        failedSince = null;
        lockedUntil = null;
        lastLoginAt = now;
    }
}
