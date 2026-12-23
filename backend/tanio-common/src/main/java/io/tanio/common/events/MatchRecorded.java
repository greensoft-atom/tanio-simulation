package io.tanio.common.events;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.Value;

/**
 * ranking → lobby: every final life of a counted match, or of a guild match, is stored (ranking.md §11, guild.md §3, D164, D172,
 * D174). One event per match;
 * the event id is the match id, so a match pays a guild only once. The aggregate id is the high half of the match id: every match
 * is its own, so a refused one holds back no other.
 */
@Value
public class MatchRecorded {
    UUID matchId;
    String mode;
    Instant endedAt;
    /** GOAL, TIME or FORFEIT; in a guild match also VOID or DRAIN (neither counts) */
    String endReason;
    /** The team that won; 0 for a draw. */
    int winner;
    /** Every player in the room at the end, with the guild of its join ticket. */
    List<Participant> participants;
    /**
     * The guild match of the lobby (D174); null outside guild matches. Only such an event can come for a match that didn't count:
     * endReason VOID or DRAIN (void), or a friendly one (a challenge: the lobby knows it, nobody wins anything).
     */
    Long guildMatchId;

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
        /**
         * Guild Clash (D178, D179): the place of the participant's side, 1 to 4 (sides alike share it), and the points of the side.
         * Null in every other mode, after VOID or DRAIN, and from a ranking before step 4h.
         */
        Integer place;
        Integer teamScore;
    }
}
