package io.tanio.player.wallet.api;

import lombok.Value;

@Value
class WalletResponse {
    long blue;
    long red;
    /** Blue gems for one red gem. 0 = converting is switched off. */
    int bluePerRed;
}
