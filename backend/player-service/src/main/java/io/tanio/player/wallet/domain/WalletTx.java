package io.tanio.player.wallet.domain;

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

/** One change of a balance. Rows are only added, never changed. */
@Entity
@Table(name = "wallet_tx")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WalletTx {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    @Enumerated(EnumType.STRING)
    private Currency currency;
    private Long delta;
    private Long balanceAfter;
    @Enumerated(EnumType.STRING)
    private WalletReason reason;
    private String refId;
    private Instant createdAt;

    /** @param wallet with the new balance */
    static WalletTx of(Wallet wallet, long delta, WalletReason reason, String refId, Instant now) {
        WalletTx tx = new WalletTx();
        tx.accountId = wallet.getAccountId();
        tx.currency = wallet.getCurrency();
        tx.delta = delta;
        tx.balanceAfter = wallet.getBalance();
        tx.reason = reason;
        tx.refId = refId;
        tx.createdAt = now;
        return tx;
    }
}
