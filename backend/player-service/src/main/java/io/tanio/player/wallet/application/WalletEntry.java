package io.tanio.player.wallet.application;

import io.tanio.player.wallet.domain.Currency;
import io.tanio.player.wallet.domain.WalletReason;
import io.tanio.player.wallet.domain.WalletTx;
import java.time.Instant;
import lombok.Value;

/** One line of the gem history, read-only. */
@Value
public class WalletEntry {
    Long id;
    Currency currency;
    /** + or −. */
    long delta;
    long balanceAfter;
    WalletReason reason;
    /** Depends on the reason, for example "3:2" = feature 3 to level 2. */
    String refId;
    Instant createdAt;

    static WalletEntry of(WalletTx t) {
        return new WalletEntry(t.getId(), t.getCurrency(), t.getDelta(), t.getBalanceAfter(), t.getReason(), t.getRefId(), t.getCreatedAt());
    }
}
