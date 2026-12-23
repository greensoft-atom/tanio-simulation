package io.tanio.lobby.contest.domain;

/**
 * The life of a contest (guild-battles.md §5, D184): DRAFT → REGISTRATION (tournaments) → RUNNING → CLOSING → FINISHED, or
 * CANCELLED before CLOSING. CLOSING holds the places and the prize rows while the prizes are paid, one row per transaction.
 */
public enum ContestStatus {
    DRAFT, REGISTRATION, RUNNING, CLOSING, FINISHED, CANCELLED;

    /** An admin may still change its name and prizes, or cancel it. */
    public boolean isChangeable() {
        return this == DRAFT || this == REGISTRATION || this == RUNNING;
    }
}
