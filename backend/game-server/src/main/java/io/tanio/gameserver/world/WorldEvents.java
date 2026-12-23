package io.tanio.gameserver.world;

import java.util.ArrayList;
import java.util.List;

/**
 * What happened in this tick that the players must hear about: the views turn it into messages (game-protocol.md §5). Cleared
 * at the start of every tick; the arrays are reused.
 */
public final class WorldEvents {

    /** Volleys, one entry per field. Positions, aim and speed are the wire values that the server also simulates. */
    public final IntList volleyTank = new IntList(64);
    public final IntList volleyClass = new IntList(64);
    public final IntList volleyLevel = new IntList(64);
    public final IntList volleyFirstBullet = new IntList(64);
    public final IntList volleyX = new IntList(64);
    public final IntList volleyZ = new IntList(64);
    public final IntList volleyAim = new IntList(64);
    public final IntList volleySpeed = new IntList(64);
    /** The input seq of the shooter's tick, for SelfVolley. */
    public final IntList volleySeq = new IntList(64);
    /** The range of the volley's bullets in whole units, rounded up: the view box is made larger by it. */
    public final IntList volleyRange = new IntList(64);

    /** Bullets that ended by a hit: protocol id, the end point in whole units and the range (rounded up). */
    public final IntList bulletEndId = new IntList(64);
    public final IntList bulletEndX = new IntList(64);
    public final IntList bulletEndZ = new IntList(64);
    public final IntList bulletEndRange = new IntList(64);

    /** TankDeath: victim, killer kind, killer tank id. */
    public final IntList deathVictim = new IntList(8);
    public final IntList deathKillerKind = new IntList(8);
    public final IntList deathKiller = new IntList(8);
    /** The killer's team at the kill (Tag tags in step 11, after other deaths of the tick may have changed teams, D176). */
    public final IntList deathKillerTeam = new IntList(8);

    /** Shapes whose health changed (each once). */
    public final IntList shapeHit = new IntList(64);
    /** Shapes destroyed, and by which tank (0 = none). */
    public final IntList shapeDestroyed = new IntList(16);
    public final IntList shapeDestroyedBy = new IntList(16);
    /** Gems taken, and by which tank. */
    public final IntList gemTaken = new IntList(4);
    public final IntList gemTakenBy = new IntList(4);

    /** Tanks that joined and left the room (RosterAdd, RosterRemove). */
    public final IntList joined = new IntList(4);
    public final IntList left = new IntList(4);
    /** The tanks of {@link #left}: a packet that sends the whole roster still names them, because RosterRemove comes last. */
    public final List<Tank> leftTanks = new ArrayList<>(4);
    /** Lives that ended: LifeEnd and the results. */
    public final List<EndedLife> endedLives = new ArrayList<>();
    /** Tanks whose life started (LifeStart, and the drones with their places). */
    public final IntList lifeStarted = new IntList(4);

    /** Mines that exploded (MineBlast): the owner's tank id and the place in wire units. */
    public final IntList blastOwner = new IntList(4);
    public final IntList blastX = new IntList(4);
    public final IntList blastZ = new IntList(4);
    /** Quick chat of players (Chat): the tank, its team when it spoke (it may leave in the same tick), Codes.CHANNEL_*, the phrase. */
    public final IntList chatTank = new IntList(4);
    public final IntList chatTeam = new IntList(4);
    public final IntList chatChannel = new IntList(4);
    public final IntList chatPhrase = new IntList(4);
    /** Emotes of players (TankEmote). */
    public final IntList emoteTank = new IntList(4);
    public final IntList emoteId = new IntList(4);
    /**
     * Battle commands of guild leaders and vices (GuildOrder, guild.md §4): the tank, its team and guild when it spoke, the command,
     * the flags and the point in wire units. Few: one per commander and 3 s.
     */
    public final IntList orderTank = new IntList(2);
    public final IntList orderTeam = new IntList(2);
    public final List<Long> orderGuild = new ArrayList<>(2);
    public final IntList orderCommand = new IntList(2);
    public final IntList orderFlags = new IntList(2);
    public final IntList orderX = new IntList(2);
    public final IntList orderZ = new IntList(2);
    /** Tag: tanks on another team since this tick (D176). */
    public final IntList teamChanged = new IntList(4);

    public void clear() {
        teamChanged.clear();
        blastOwner.clear();
        blastX.clear();
        blastZ.clear();
        chatTank.clear();
        chatTeam.clear();
        chatChannel.clear();
        chatPhrase.clear();
        emoteTank.clear();
        emoteId.clear();
        orderTank.clear();
        orderTeam.clear();
        orderGuild.clear();
        orderCommand.clear();
        orderFlags.clear();
        orderX.clear();
        orderZ.clear();
        volleyTank.clear();
        volleyClass.clear();
        volleyLevel.clear();
        volleyFirstBullet.clear();
        volleyX.clear();
        volleyZ.clear();
        volleyAim.clear();
        volleySpeed.clear();
        volleySeq.clear();
        volleyRange.clear();
        bulletEndId.clear();
        bulletEndX.clear();
        bulletEndZ.clear();
        bulletEndRange.clear();
        deathVictim.clear();
        deathKillerKind.clear();
        deathKiller.clear();
        deathKillerTeam.clear();
        shapeHit.clear();
        shapeDestroyed.clear();
        shapeDestroyedBy.clear();
        gemTaken.clear();
        gemTakenBy.clear();
        joined.clear();
        left.clear();
        leftTanks.clear();
        endedLives.clear();
        lifeStarted.clear();
    }
}
