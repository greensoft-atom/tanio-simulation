package io.tanio.identity.account.domain;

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

/** One login attempt, good or bad. */
@Entity
@Table(name = "login_history")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LoginHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    private String ip;
    @Enumerated(EnumType.STRING)
    private LoginResult result;
    private String clientVersion;
    private Instant createdAt;

    public static LoginHistory of(Long accountId, LoginResult result, ClientInfo client, Instant now) {
        LoginHistory entry = new LoginHistory();
        entry.accountId = accountId;
        entry.result = result;
        entry.ip = client.getIp();
        entry.clientVersion = client.getVersion();
        entry.createdAt = now;
        return entry;
    }
}
