package io.tanio.lobby.guild.domain;

/** The life of a guild (database.md §5): CREATING until the fee is paid, then ACTIVE, at the end DISBANDED. */
public enum GuildStatus {
    CREATING, ACTIVE, DISBANDED
}
