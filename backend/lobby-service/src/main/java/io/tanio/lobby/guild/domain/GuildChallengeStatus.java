package io.tanio.lobby.guild.domain;

/**
 * OPEN until it is answered or runs out; a challenge at a time is AGREED first (D183). Then ACCEPTED (with its guild match),
 * DECLINED, CANCELLED or EXPIRED (guild-battles.md §4).
 */
public enum GuildChallengeStatus {
    OPEN, AGREED, ACCEPTED, DECLINED, CANCELLED, EXPIRED
}
