package io.tanio.lobby.guild.domain;

/** How players get in (guild.md §1): OPEN at once, REQUEST with the OK of the leader or a vice, CLOSED only by an invite. */
public enum JoinPolicy {
    OPEN, REQUEST, CLOSED
}
