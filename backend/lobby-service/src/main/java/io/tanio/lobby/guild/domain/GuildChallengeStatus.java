package io.tanio.lobby.guild.domain;

/** OPEN for 10 minutes, then ACCEPTED (with its guild match), DECLINED, CANCELLED or EXPIRED (guild-battles.md §4). */
public enum GuildChallengeStatus {
    OPEN, ACCEPTED, DECLINED, CANCELLED, EXPIRED
}
