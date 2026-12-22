package io.tanio.gameserver.world;

import io.tanio.game.result.EndReason;
import java.time.Instant;
import lombok.Value;

/** A life that ended in this tick: what LifeEnd says to the player and what the result says to ranking (realtime-and-rooms.md §9). */
@Value
public class EndedLife {
    Tank tank;
    EndReason reason;
    /** Codes.KILLER_NONE, KILLER_TANK, KILLER_SHAPE */
    int killerKind;
    int killerTankId;
    /** 0 = none: a bot, a shape or another reason */
    long killerAccountId;
    Instant startedAt;
    Instant endedAt;
    /** Battle exp at the end, whole. */
    long score;
    /** score − the exp at the start, whole (D117). */
    long earned;
    int maxLevel;
    int kills;
    int botKills;
    int shapes;
    int gems;
    long activeSeconds;
    /** The battle level of the next life. */
    int respawnLevel;
    /** Uses per Codes.ITEM_* in this life (index 0 unused). */
    int[] itemsUsed;
}
