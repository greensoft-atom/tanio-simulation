package io.tanio.common.events;

import java.time.Instant;
import java.util.Map;
import lombok.Value;

/**
 * ranking → player: one life was stored (ranking.md §2, §7). The event id is the life id, so a life is paid only once, also if it
 * was stored twice by mistake. The account id is the aggregate id. A life with a guild goes to the lobby too, for the guild exp
 * (guild.md §7, D154).
 */
@Value
public class ResultRecorded {
    String mode;
    Instant endedAt;
    /** Battle exp at the end. */
    long score;
    /** Exp gained in this life: the base of the player exp (D117). */
    long earned;
    int activeSeconds;
    int kills;
    int botKills;
    int shapes;
    /** Gems picked up, not their value. */
    int gems;
    int maxLevel;
    String endReason;
    /** Item code → uses of equipment in the life, taken from the inventory (D152); null if none, and in events of older versions. */
    Map<String, Integer> itemsUsed;
    /** The guild of the join ticket; null without a guild, and in events of older versions. */
    Long guildId;
    /**
     * Only in the final life of a match (endReason MATCH_END, D171), else null: a counted match, active long enough. Only then do a
     * win, the win bonus and the match quests count. A final life with maxLevel 0 was no life (dead or waiting at the end).
     */
    Boolean qualified;
    /** Only in the final life of a match: true for the winner's team, false for the others; null for a draw and outside matches. */
    Boolean won;
    /** True for a life in a friendly guild match (a challenge): no quest counts it (D165, D174); null otherwise and in older events. */
    Boolean friendly;

    /** The final life of a counted match that the player played long enough: PLAY_MATCHES counts it. Not a getter: not in the JSON. */
    public boolean qualifiedMatch() {
        return Boolean.TRUE.equals(qualified);
    }

    /** A qualified match that its team won: the win bonus, WIN_MATCHES and the guild exp per win count it. */
    public boolean qualifiedWin() {
        return qualifiedMatch() && Boolean.TRUE.equals(won);
    }
}
