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
}
