package io.tanio.player.me.application;

import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.ProgressionInfo;
import io.tanio.player.shop.application.LoadoutInfo;
import io.tanio.player.wallet.application.WalletInfo;
import lombok.Value;

/** Everything that the own profile page needs. The controller turns it into the JSON answer. */
@Value
public class MyProfile {

    Player player;
    ProgressionInfo progression;
    WalletInfo wallet;
    LoadoutInfo loadout;
}
