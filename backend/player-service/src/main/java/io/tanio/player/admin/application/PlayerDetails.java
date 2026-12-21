package io.tanio.player.admin.application;

import io.tanio.player.profile.application.PlayerInfo;
import io.tanio.player.progression.application.FeatureInfo;
import io.tanio.player.progression.application.ProgressionInfo;
import io.tanio.player.progression.application.TankClassesInfo;
import io.tanio.player.shop.application.LoadoutInfo;
import io.tanio.player.shop.application.OwnedItem;
import io.tanio.player.wallet.application.WalletInfo;
import java.util.List;
import lombok.Value;

/** Everything about one player on one page, read-only. */
@Value
public class PlayerDetails {
    PlayerInfo player;
    ProgressionInfo progression;
    List<FeatureInfo> features;
    TankClassesInfo tankClasses;
    WalletInfo wallet;
    List<OwnedItem> items;
    LoadoutInfo loadout;
}
