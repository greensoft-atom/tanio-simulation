package io.tanio.lobby.guild.domain;

/** What a guild match is (guild-battles.md §1): a ranked war from the queue, a challenge (friendly); CLASH and CONTEST come later. */
public enum GuildMatchKind {
    RANKED, CHALLENGE, CLASH, CONTEST
}
