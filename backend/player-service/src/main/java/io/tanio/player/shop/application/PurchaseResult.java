package io.tanio.player.shop.application;

import io.tanio.player.progression.application.LevelInfo;
import io.tanio.player.wallet.application.WalletInfo;
import lombok.Value;

/** What the client shows after a purchase, so it needs no second request. */
@Value
public class PurchaseResult {
    Long purchaseId;
    Received received;
    WalletInfo wallet;
    int vipLevel;
    LevelInfo level;
}
