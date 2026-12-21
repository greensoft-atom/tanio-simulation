package io.tanio.player.progression.application;

import io.tanio.player.wallet.application.WalletInfo;
import lombok.Value;

/** What the client shows after an upgrade, so it needs no second request. */
@Value
public class UpgradeResult {
    CannonInfo cannon;
    WalletInfo wallet;
    int vipLevel;
}
