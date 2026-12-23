package io.tanio.common.events;

import lombok.Value;

/**
 * lobby → player: a player joined or left a guild (guild.md §9, D173); also when a guild became active (its leader), was disbanded
 * (every member) or an admin sent all cards again. The account id is the aggregate id. player-service keeps the guild in
 * {@code player.guild_id} and sends it on in {@link ProfileChanged}, so ranking shows the tag on the boards.
 */
@Value
public class GuildMembershipChanged {
    /** Null: in no guild now. */
    Long guildId;
    /**
     * +1 for every join and leave of this account ({@code player_card.guild_version} in lobby). A receiver ignores a lower version
     * than the one it has; the same version again changes nothing that is right already.
     */
    long version;
}
