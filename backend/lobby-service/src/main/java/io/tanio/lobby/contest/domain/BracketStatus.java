package io.tanio.lobby.contest.domain;

/**
 * A slot of a tournament bracket (D186): WAITING for its guilds or its time, DUE (its squads are open), PLAYING (its guild match),
 * DECIDED (a winner, or none: both out).
 */
public enum BracketStatus {
    WAITING, DUE, PLAYING, DECIDED
}
