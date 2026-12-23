package io.tanio.gameserver.world;

import io.tanio.game.result.EndReason;
import io.tanio.game.result.MatchPart;
import java.time.Instant;
import lombok.Value;
import lombok.With;

/** A life that ended in this tick: what LifeEnd says to the player and what the result says to ranking (realtime-and-rooms.md §9). */
@Value
public class EndedLife {
    Tank tank;
    /** The team of the life: in Tag a killed tank is on its killer's team at once (D176). */
    int team;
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
    /** The match of a final life (MATCH_END, game-modes.md §8); null for every other life. */
    @With
    MatchPart match;

    /**
     * The final life of a player who is dead or waits for the next match when the match ends (D163): nothing happened in it. It
     * goes to ranking only, not to the player's view: there was no life on the screen.
     */
    public static EndedLife empty(Tank tank, Instant now, MatchPart match) {
        return new EndedLife(tank, tank.team, EndReason.MATCH_END, 0, 0, 0, now, now, 0, 0, 0, 0, 0, 0, 0, 0, 1,
                new int[tank.itemsUsed.length], match);
    }
}
