package io.tanio.player.profile.application;

import io.tanio.player.profile.domain.Player;
import io.tanio.player.profile.domain.PlayerStatus;
import java.time.Instant;
import lombok.Value;

/** The player row, read-only, for the admin pages. */
@Value
public class PlayerInfo {
    Long accountId;
    /** As the game shows it: Tank48213#0042. */
    String name;
    PlayerStatus status;
    int level;
    long exp;
    long totalExp;
    int vipLevel;
    long vipPoints;
    Long guildId;
    Instant createdAt;

    public static PlayerInfo of(Player p) {
        return new PlayerInfo(p.getAccountId(), p.getNickname() + "#" + p.tagText(), p.getStatus(), p.getLevel(), p.getExp(),
                p.getTotalExp(), p.getVipLevel(), p.getVipPoints(), p.getGuildId(), p.getCreatedAt());
    }
}
