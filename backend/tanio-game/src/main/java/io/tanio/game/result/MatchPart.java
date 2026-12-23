package io.tanio.game.result;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;
import lombok.Value;

/**
 * The match in the final life result of a player (game-modes.md §8, D163, D171): the match itself, the same in every final life of
 * it, and what this player did in the whole match. ranking keeps the match once and a row per player; player-service, ranking and
 * the lobby pay a win only for a qualified one. Like {@link LifeResult}, every field is an object, so a missing one refuses only
 * this result.
 */
@Value
@Builder(toBuilder = true)
public class MatchPart {

    /** more than any room has seats */
    public static final int MAX_PLAYERS = 255;

    /** time-ordered UUID made by the game-server, the same in every final life of the match */
    UUID matchId;
    Instant startedAt;
    Instant endedAt;
    /** {@link MatchEnd} name */
    String endReason;
    /** the team that won; 0 for a draw or no winner (DRAIN) */
    Integer winner;
    /** every team had enough humans for at least half of the match; else nobody wins anything */
    Boolean counted;
    /** this player's team, and its kills, exp gained and active seconds in all its lives of the match */
    Integer team;
    Integer kills;
    Long score;
    Integer seconds;
    /** counted, active long enough and in the room at the end (who left gets false): only then does a win pay */
    Boolean qualified;
    /** true for the winner's team, false for the others, null for a draw or no winner */
    Boolean won;
    /**
     * how many final lives the match has (step 4f): ranking knows when it has all of them (ranking.md §11). Null from a game-server
     * before step 4f: the life counts, the match gives the lobby nothing.
     */
    Integer players;
    /**
     * the guild match of the lobby that the room played (D165, D174): ranking passes it on in MatchRecorded, also for a match that
     * didn't count. Null outside guild matches, and from a game-server before step 4g
     */
    Long guildMatchId;
    /**
     * Guild Clash (D178): the place of this player's side, 1 to 4 (sides with as many points share it; a winner by the goal or a
     * forfeit is 1), and the points of the side. Null in every other mode, after VOID or DRAIN, and from a game-server before 4h
     */
    Integer place;
    Integer teamScore;

    /** @return what is wrong with this part, or null */
    public String problem() {
        Object[] values = {matchId, startedAt, endedAt, endReason, winner, counted, team, kills, score, seconds, qualified};
        String[] names = {"matchId", "startedAt", "endedAt", "endReason", "winner", "counted", "team", "kills", "score", "seconds",
                "qualified"};
        for (int i = 0; i < values.length; i++) {
            if (values[i] == null) {
                return "no " + names[i];
            }
        }
        if (MatchEnd.ofName(endReason) == null) {
            return "unknown endReason " + endReason;
        }
        if (endedAt.isBefore(startedAt)) {
            return "endedAt is before startedAt";
        }
        if (winner < 0 || winner > 4 || team < 1 || team > 4) {
            return "winner 0 to 4, team 1 to 4";
        }
        if (kills < 0 || score < 0 || seconds < 0) {
            return "a number is negative";
        }
        if (players != null && (players < 1 || players > MAX_PLAYERS)) {
            return "players 1 to " + MAX_PLAYERS;
        }
        if (guildMatchId != null && guildMatchId <= 0) {
            return "guildMatchId above 0";
        }
        if (qualified && !counted) {
            return "qualified, but the match didn't count";
        }
        if ((winner == 0) != (won == null) || won != null && won != (winner.equals(team))) {
            return "won must be null without a winner, else whether team is the winner";
        }
        if ((place == null) != (teamScore == null) || place != null && (place < 1 || place > 4 || teamScore < 0)) {
            return "place and teamScore together: place 1 to 4, teamScore not negative";
        }
        if (place != null && guildMatchId == null) {
            return "place only in a guild match";
        }
        if (place != null && winner > 0 && (place == 1) != winner.equals(team)) {
            return "place 1 is the winner's";
        }
        return null;
    }
}
