package io.tanio.lobby.guild.domain;

/** guild.md §1: one leader, up to 2 vices, the rest members. */
public enum GuildRole {
    LEADER, VICE, MEMBER;

    /** Leader and vices: accept and reject requests, invite, kick members, broadcast. */
    public boolean leads() {
        return this != MEMBER;
    }
}
