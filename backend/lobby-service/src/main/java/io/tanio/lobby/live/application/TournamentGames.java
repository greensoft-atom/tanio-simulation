package io.tanio.lobby.live.application;

import io.tanio.lobby.guild.application.GuildMatches;
import java.time.Instant;
import java.util.List;
import lombok.Value;

/**
 * The tournament games of the squads (guild-battles.md §5.3, D186). The module contest opens a squad per guild for a game of a slot
 * of its bracket ({@link SquadService#tournamentSquads}); when both squads are ready, the squad timer starts the game through this
 * interface, which the module contest implements: live may not call contest, and contest decides under the tournament's lock
 * whether the slot still plays this game, and stores the guild match in the same transaction.
 */
public interface TournamentGames {

    /** A game of a slot: the tournament, the round (1 first), the slot in the round (0 first) and the game (1; 1 to 3 in the final). */
    @Value
    class Key {
        long contestId;
        int round;
        int slot;
        int gameNo;
    }

    /** A guild's squad for a game: its side (1 = A, Blue), its roster (who may join), the size, and the times of its start. */
    @Value
    class Opening {
        long guildId;
        Key key;
        int team;
        int size;
        List<Long> roster;
        Instant dueAt;
        /** From this time on both squads start with their fewest ready members (60 % of the size), not only when full. */
        Instant fewerFrom;
        int fewest;
    }

    /**
     * Stores the game for these sides (A first, each with the ready members of its squad), if the slot still plays this game now.
     *
     * @return null if it doesn't (it was decided meanwhile, or an admin replays it): the squads don't start
     * @throws io.tanio.lobby.guild.application.GuildWarNotReady with the starters that can't play
     */
    GuildMatches.Created store(Key key, List<GuildMatches.Side> sides);

    /** The stored game got no room, or its start failed before any ticket: VOID, and the slot may start this game again. */
    void notStarted(Key key, long guildMatchId, boolean noRoom);
}
