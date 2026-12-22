package io.tanio.player.me.application;

import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.ProgressionInfo;
import io.tanio.player.shop.application.LoadoutInfo;
import lombok.Value;

/** The public profile card: GET /players/{id}. Nothing private: no gems, no birthday, no items. */
@Value
public class PlayerCard {

    Long accountId;
    String nickname;
    /** Always 4 digits. The client shows nickname#tag. */
    String tag;
    int level;
    int grade;
    MyProfile.Cannon cannon;
    int vipLevel;
    Look look;

    /** Ids of item_def. Empty = the standard look. */
    @Value
    public static class Look {
        Long avatarId;
        Long cannonShapeId;
        Long skinId;
    }

    static PlayerCard of(Player player, ProgressionInfo progression, LoadoutInfo loadout) {
        return new PlayerCard(player.getAccountId(), player.getNickname(), player.tagText(), player.getLevel(), progression.getGrade(),
                new MyProfile.Cannon(progression.getCannonLevel(), progression.getCannonStars()), player.getVipLevel(),
                new Look(loadout.getAvatarId(), loadout.getCannonShapeId(), loadout.getSkinId()));
    }
}
