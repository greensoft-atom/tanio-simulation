package io.tanio.common.events;

import lombok.Value;

/**
 * lobby → player and ranking: the name, tag or level of a guild changed, it became active or was disbanded (guild.md §9, D173).
 * The guild id is the aggregate id. The receivers keep a copy in {@code guild_card}, for the profile card and the boards.
 */
@Value
public class GuildChanged {
    String name;
    /** Null after disbanding: the guild is shown nowhere any more. */
    String tag;
    int level;
    /**
     * {@code guild.version}: +1 for every change of name, tag or level. A receiver ignores a lower version than the one it has; the
     * same version again (an admin sends all cards) changes nothing that is right already.
     */
    long version;
}
