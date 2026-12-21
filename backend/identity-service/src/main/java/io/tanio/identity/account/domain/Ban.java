package io.tanio.identity.account.domain;

import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One ban of an account. It's active until it's lifted by an admin or, after its end, by {@code BanExpiryJob}. */
@Entity
@Table(name = "ban")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Ban {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    private String reason;
    private Long createdBy;
    private Instant createdAt;
    private Instant expiresAt;
    private Instant liftedAt;
    private Long liftedBy;

    /** @param expiresAt null = for ever */
    public static Ban create(Long accountId, String reason, Instant expiresAt, Long adminId, Instant now) {
        Ban ban = new Ban();
        ban.accountId = accountId;
        ban.reason = reason;
        ban.expiresAt = expiresAt;
        ban.createdBy = adminId;
        ban.createdAt = now;
        return ban;
    }

    public boolean isExpired(Instant now) {
        return expiresAt != null && !now.isBefore(expiresAt);
    }

    /** @param adminId null = the ban ended by itself */
    public void lift(Long adminId, Instant now) {
        liftedAt = now;
        liftedBy = adminId;
    }
}
