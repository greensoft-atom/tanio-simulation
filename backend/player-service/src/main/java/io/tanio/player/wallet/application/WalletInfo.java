package io.tanio.player.wallet.application;

import lombok.Value;

/** The gems of one player, read-only. */
@Value
public class WalletInfo {

    long blue;
    long red;
}
