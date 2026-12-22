package io.tanio.player.payment.application;

import io.tanio.player.wallet.application.WalletInfo;
import lombok.Value;

/** The answer of confirm: the order and the gems of the player now. */
@Value
public class OrderResult {
    OrderInfo order;
    WalletInfo wallet;
}
