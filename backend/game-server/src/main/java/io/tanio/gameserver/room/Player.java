package io.tanio.gameserver.room;

import io.tanio.gameserver.view.ViewState;
import io.tanio.gameserver.world.Tank;

/** A human in a room: its tank, its connection (null while it's lost) and what it knows. Only the room's worker uses it. */
final class Player {

    final Tank tank;
    final ViewState view;
    Connection connection;
    /** The tick when the connection was lost, or −1. The tank waits 30 s (realtime-and-rooms.md §4). */
    long lostAtTick = -1;
    /** Leave during a fight: the tank stays until 10 s pass without damage by a tank. */
    boolean leavingInFight;
    final long joinedAtTick;
    /**
     * The newest ticket says: a leader or vice of the tank's guild (D173), so it may give battle commands. A new ticket of a takeover
     * changes it; the guild and the tag of the tank stay for the whole visit (D155).
     */
    boolean guildCommander;
    /** Respawn came before the respawn delay of a guild mode (D174): the next life starts when the delay is over. */
    boolean respawnWanted;

    Player(Tank tank, ViewState view, Connection connection, long joinedAtTick) {
        this.tank = tank;
        this.view = view;
        this.connection = connection;
        this.joinedAtTick = joinedAtTick;
    }

    long accountId() {
        return tank.accountId();
    }
}
