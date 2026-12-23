package io.tanio.common.events;

import lombok.Value;

/**
 * player → ranking and lobby: what others see of a player changed, its guild included. Sent whenever {@code player.profile_version}
 * rises (ranking.md §6, D118, D133); a receiver ignores a version it has seen already. The account id is the aggregate id.
 */
@Value
public class ProfileChanged {
    String nickname;
    int tag;
    /** Item code; empty = the standard look. */
    String avatar;
    int level;
    int vipLevel;
    /** BANNED and DELETED are hidden on the boards. */
    AccountStatus status;
    long profileVersion;
    /** From step 4f (D173): the guild of the player, from GuildMembershipChanged of lobby; null = none. */
    Long guildId;
}
