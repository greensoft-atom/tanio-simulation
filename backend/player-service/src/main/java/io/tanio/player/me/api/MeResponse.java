package io.tanio.player.me.api;

import io.tanio.player.me.application.MyProfile;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.ProgressionInfo;
import io.tanio.player.shop.application.LoadoutInfo;
import java.util.List;
import lombok.Value;

@Value
public class MeResponse {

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
    Gems wallet;
    int vipLevel;
    Equipped loadout;

    @Value
    public static class Cannon {
        int level;
        int stars;
    }

    @Value
    public static class Gems {
        long blue;
        long red;
    }

    /** Item ids. Empty = the standard look or an empty slot. */
    @Value
    public static class Equipped {
        Long avatarId;
        Long cannonShapeId;
        Long skinId;
        List<Long> slots;
    }

    static MeResponse of(MyProfile profile) {
        Player player = profile.getPlayer();
        ProgressionInfo progression = profile.getProgression();
        LoadoutInfo loadout = profile.getLoadout();
        return new MeResponse(
                player.getAccountId(),
                player.getNickname(),
                String.format("%04d", player.getTag()),
                player.getLevel(),
                progression.getGrade(),
                player.getExp(),
                progression.getExpToNext(),
                progression.getFreeFeaturePoints(),
                progression.getFreeClassChoices(),
                new Cannon(progression.getCannonLevel(), progression.getCannonStars()),
                new Gems(profile.getWallet().getBlue(), profile.getWallet().getRed()),
                player.getVipLevel(),
                new Equipped(loadout.getAvatarItemId(), loadout.getCannonShapeItemId(), loadout.getSkinItemId(), loadout.getSlotItemIds()));
    }
}
