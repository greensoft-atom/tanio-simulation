package io.tanio.identity.account.domain;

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

/** One logged-in device. Only the hash of the refresh token is stored. */
@Entity
@Table(name = "auth_session")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuthSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    private String tokenHash;
    private String prevTokenHash;
    private Instant rotatedAt;
    private Instant expiresAt;
    private Instant revokedAt;
    @Enumerated(EnumType.STRING)
    private RevokeReason revokeReason;
    private String clientVersion;
    private String device;
    private String ip;
    private Instant createdAt;

    public static AuthSession start(Long accountId, String tokenHash, ClientInfo client, Instant now, Duration lifetime) {
        AuthSession session = new AuthSession();
        session.accountId = accountId;
        session.tokenHash = tokenHash;
        session.rotatedAt = now;
        session.expiresAt = now.plus(lifetime);
        session.clientVersion = client.getVersion();
        session.device = client.getDevice();
        session.ip = client.getIp();
        session.createdAt = now;
        return session;
    }

    public enum RefreshResult {
        OK, REFUSED,
        /** An old token was used: the session has just been ended. */
        STOLEN
    }

    public boolean isActive(Instant now) {
        return revokedAt == null && now.isBefore(expiresAt);
    }

    /**
     * Exchanges the refresh token for a new one. Every token works once, with one exception: a phone can lose the answer
     * and ask again, so the token before the current one is accepted for a short time. If it comes later, somebody
     * else has a copy of it, and the session ends for both.
     */
    public RefreshResult refresh(String usedHash, String newHash, Instant now, Duration repeatTime, Duration lifetime) {
        if (!isActive(now)) {
            return RefreshResult.REFUSED;
        }
        if (usedHash.equals(tokenHash)) {
            prevTokenHash = tokenHash;
            rotatedAt = now;
        } else if (!usedHash.equals(prevTokenHash)) {
            return RefreshResult.REFUSED; // a wrong token. It doesn't end the session, or everybody could log out others by guessing ids
        } else if (!now.isBefore(rotatedAt.plus(repeatTime))) {
            revoke(RevokeReason.REUSE, now);
            return RefreshResult.STOLEN;
        } // else: the same token again. rotatedAt stays, so the repeat time can't be made longer
        tokenHash = newHash;
        expiresAt = now.plus(lifetime);
        return RefreshResult.OK;
    }

    /** The client was updated since the login. */
    public void useClientVersion(String version) {
        clientVersion = version;
    }

    public void revoke(RevokeReason reason, Instant now) {
        if (revokedAt == null) {
            revokedAt = now;
            revokeReason = reason;
        }
    }
}
