package io.tanio.lobby.contest.domain;

/**
 * A guild in a contest: REGISTERED (beyond max_guilds it waits, in the order of registration) and CHECKED_IN for tournaments; ACTIVE
 * while it counts (a tournament: seated); OUT when it left or lost.
 */
public enum ContestEntryStatus {
    REGISTERED, CHECKED_IN, ACTIVE, OUT
}
