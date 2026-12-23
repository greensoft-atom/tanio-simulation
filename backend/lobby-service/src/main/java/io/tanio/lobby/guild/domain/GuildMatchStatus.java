package io.tanio.lobby.guild.domain;

/**
 * The life of a guild match (guild-battles.md §7, D175): CREATED (stored, the room is being opened), RESERVED (the room is open: the
 * warm-up and the match), then FINISHED (a result came) or VOID (no room, no players, a timeout, an admin). The lobby doesn't follow
 * the phases of the room, so PLAYING isn't used.
 */
public enum GuildMatchStatus {
    CREATED, RESERVED, FINISHED, VOID;

    /** Not ended yet: a result, the timeout or an admin ends it. */
    public boolean isOpen() {
        return this == CREATED || this == RESERVED;
    }
}
