package io.tanio.common.events;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.Value;

/**
 * ranking → lobby: every final life of a counted match is stored (ranking.md §11, guild.md §3, D164, D172). One event per match;
 * the event id is the match id, so a match pays a guild only once. The aggregate id is the high half of the match id: every match
 * is its own, so a refused one holds back no other.
 */
@Value
public class MatchRecorded {
    UUID matchId;
    String mode;
    Instant endedAt;
    /** GOAL, TIME or FORFEIT (a drain never counts) */
    String endReason;
    /** The team that won; 0 for a draw. */
    int winner;
    /** Every player in the room at the end, with the guild of its join ticket. */
    List<Participant> participants;

    @Value
    public static class Participant {
        long accountId;
        int team;
        /** The guild of the join ticket; null without one. The lobby goes by the membership it knows now. */
        Long guildId;
        /** true for the winner's team, false for the others; null for a draw */
        Boolean won;
        /** active long enough in the match: only then does it count for the guild */
        boolean qualified;
        int kills;
        /** active seconds in the match */
        int seconds;
    }
}
