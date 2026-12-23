package io.tanio.lobby.guild.domain;

/**
 * The stats in a guild match (guild-battles.md §2, D183): NORMAL with every player's persistent bonuses, classes and equipment;
 * EQUAL without the bonuses and the equipment, with every class open, so the better team wins. The lobby signs the tickets so.
 */
public enum StatPolicy {
    NORMAL, EQUAL
}
