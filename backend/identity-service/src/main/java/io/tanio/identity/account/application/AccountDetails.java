package io.tanio.identity.account.application;

import io.tanio.identity.account.domain.AuthSession;
import io.tanio.identity.account.domain.Ban;
import io.tanio.identity.account.domain.LoginHistory;
import io.tanio.identity.account.domain.LoginResult;
import java.time.Instant;
import java.util.List;
import lombok.Value;

/** Everything about one account on one page, read-only. */
@Value
public class AccountDetails {

    AccountInfo account;
    /** The devices that are logged in now. */
    List<Session> sessions;
    List<BanEntry> bans;
    /** The last 20 attempts, good or bad. */
    List<Login> lastLogins;

    @Value
    public static class Session {
        Long id;
        String device;
        String clientVersion;
        String ip;
        Instant createdAt;
        Instant lastUsedAt;

        static Session of(AuthSession s) {
            return new Session(s.getId(), s.getDevice(), s.getClientVersion(), s.getIp(), s.getCreatedAt(), s.getRotatedAt());
        }
    }

    @Value
    public static class BanEntry {
        String reason;
        Long createdBy;
        Instant createdAt;
        /** Empty = for ever. */
        Instant until;
        /** Empty = the ban is active. */
        Instant liftedAt;
        /** Empty = it ended by itself. */
        Long liftedBy;

        static BanEntry of(Ban b) {
            return new BanEntry(b.getReason(), b.getCreatedBy(), b.getCreatedAt(), b.getExpiresAt(), b.getLiftedAt(), b.getLiftedBy());
        }
    }

    @Value
    public static class Login {
        Instant at;
        LoginResult result;
        String ip;
        String clientVersion;

        static Login of(LoginHistory l) {
            return new Login(l.getCreatedAt(), l.getResult(), l.getIp(), l.getClientVersion());
        }
    }
}
