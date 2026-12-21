package io.tanio.player.me.application;

import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.ProgressionInfo;
import io.tanio.player.shop.application.LoadoutInfo;
import io.tanio.player.wallet.application.WalletInfo;
import lombok.Value;

/** The own profile on one page: the answer of GET /me. */
@Value
public class MyProfile {

    Long accountId;
    String nickname;
    /** Always 4 digits. The client shows nickname#tag. */
    String tag;
    int level;
    int grade;
    long exp;
    /** Exp needed for the next level, 0 at the highest level. */
    long expToNext;
    int freeFeaturePoints;
    int freeClassChoices;
    Cannon cannon;
    WalletInfo wallet;
    int vipLevel;
    LoadoutInfo loadout;

    @Value
    public static class Cannon {
        int level;
        int stars;
    }

    static MyProfile of(Player player, ProgressionInfo progression, WalletInfo wallet, LoadoutInfo loadout) {
        return new MyProfile(player.getAccountId(), player.getNickname(), player.tagText(),
                player.getLevel(), progression.getGrade(), player.getExp(), progression.getExpToNext(),
                progression.getFreeFeaturePoints(), progression.getFreeClassChoices(),
                new Cannon(progression.getCannonLevel(), progression.getCannonStars()),
                wallet, player.getVipLevel(), loadout);
    }
}
