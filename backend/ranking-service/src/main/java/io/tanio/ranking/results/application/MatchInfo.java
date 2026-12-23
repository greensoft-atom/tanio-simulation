package io.tanio.ranking.results.application;

import io.tanio.ranking.results.domain.MatchParticipant;
import io.tanio.ranking.results.domain.MatchRecord;
import java.time.Instant;
import lombok.Value;

/** One match of a player (GET /me/match-results, ranking.md §11): the match, and what the player did in it. */
@Value
public class MatchInfo {
    String matchId;
    String mode;
    Instant startedAt;
    Instant endedAt;
    /** GOAL, TIME, FORFEIT, DRAIN, VOID (a guild match that wasn't played, D174) */
    String endReason;
    /** The team that won; 0 for a draw or no winner. */
    int winner;
    /** Every team had enough humans for half of the match; else nobody won anything. */
    boolean counted;
    int team;
    /** WON, LOST, DRAW, or NONE for a match that was stopped (DRAIN) or not played (VOID): nobody won, nobody lost */
    String outcome;
    /** The win, the win bonus and the match quests count only then. */
    boolean qualified;
    /** Exp earned in the match, all lives. */
    long score;
    int kills;
    /** Active seconds in the match. */
    int seconds;

    static MatchInfo of(MatchRecord m, MatchParticipant p) {
        boolean stopped = "DRAIN".equals(m.getEndReason()) || "VOID".equals(m.getEndReason());
        String outcome = p.getWon() != null ? (p.getWon() ? "WON" : "LOST") : stopped ? "NONE" : "DRAW";
        return new MatchInfo(m.getMatchId().toString(), m.getMode(), m.getStartedAt(), m.getEndedAt(), m.getEndReason(),
                m.getWinner() == null ? 0 : m.getWinner(), m.isCounted(), p.getTeam(), outcome, p.isQualified(), p.getScore(),
                p.getKills(), p.getSeconds());
    }
}
