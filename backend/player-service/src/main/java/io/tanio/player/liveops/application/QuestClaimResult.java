package io.tanio.player.liveops.application;

import io.tanio.player.progression.application.LevelInfo;
import io.tanio.player.shop.application.Received;
import io.tanio.player.wallet.application.WalletInfo;
import lombok.Value;

/** What a quest gave, and the new wallet and level, so the client needs no second request. */
@Value
public class QuestClaimResult {
    Long questId;
    Received received;
    WalletInfo wallet;
    LevelInfo level;
}
