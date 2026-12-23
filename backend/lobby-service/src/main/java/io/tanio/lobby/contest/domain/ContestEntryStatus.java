package io.tanio.lobby.contest.domain;

/** A guild in a contest: REGISTERED, WAITING and CHECKED_IN for tournaments; ACTIVE while it counts; OUT when it left or lost. */
public enum ContestEntryStatus {
    REGISTERED, WAITING, CHECKED_IN, ACTIVE, OUT
}
