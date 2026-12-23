package io.tanio.lobby.guild.domain;

/**
 * What a guild match is (guild-battles.md §1): a ranked war from the queue, a challenge (friendly), a Guild Clash of 3 or 4 guilds
 * from the clash queue (step 4h); CONTEST comes with the contests (Phase 5).
 */
public enum GuildMatchKind {
    RANKED, CHALLENGE, CLASH, CONTEST
}
