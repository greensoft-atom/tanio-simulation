package io.tanio.lobby.guild.domain;

/** Why the treasury of a guild changed (guild.md §3); the reference of each is in {@link GuildTreasuryTx#getRefId()}. */
public enum TreasuryReason {
    /** a won match of a match mode; ref = the match id */
    MATCH,
    /** Guild War (step 4g); ref = the guild match id */
    GUILD_MATCH,
    /** a contest prize (Phase 5); ref = the contest id */
    CONTEST,
    /** the leader paid a member; ref = the payout id */
    PAYOUT,
    /** a correction by an admin; ref = the audit id */
    ADMIN,
    /** what was left when the guild was disbanded by an admin or by a deleted account; ref = "-" */
    DISBAND
}
