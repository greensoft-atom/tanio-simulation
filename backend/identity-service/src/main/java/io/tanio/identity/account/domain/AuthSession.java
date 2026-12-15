package io.tanio.identity.account.domain;

import java.time.Duration;
import java.time.Instant;
import javax.persistence.Entity;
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
    private String revokeReason;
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
}
