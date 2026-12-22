package io.tanio.gameserver.view;

import io.tanio.game.data.Stat;
import io.tanio.gameserver.world.EndedLife;
import io.tanio.gameserver.world.IntList;
import io.tanio.gameserver.world.Tank;
import java.util.Arrays;

/**
 * What one player knows (realtime-and-rooms.md §5.6): the tanks, shapes and gems in its view with the values sent last, and the
 * values of its own tank sent last. The next packet carries only the differences. Only the room's worker thread uses it.
 */
public final class ViewState {

    private static final int TANKS = 256;

    // ---------------------------------------------------------------- other tanks, by id
    final boolean[] tankKnown = new boolean[TANKS];
    final int[] tankX = new int[TANKS];
    final int[] tankZ = new int[TANKS];
    final int[] tankAim = new int[TANKS];
    final int[] tankHealth = new int[TANKS];
    final int[] tankLevel = new int[TANKS];
    final int[] tankClass = new int[TANKS];
    final int[] tankFlags = new int[TANKS];
    final int[] droneAlive = new int[TANKS];
    final int[] droneSpeed = new int[TANKS];

    // ---------------------------------------------------------------- shapes and gems, by slot
    final boolean[] shapeKnown;
    /** The serial of the appearance that the player knows: a shape that came back elsewhere is another one. */
    final int[] shapeSerial;
    final int[] shapeHealth;
    final IntList knownShapes = new IntList(64);
    /** The ids of the mines that the player knows: a few at most. */
    final IntList knownMines = new IntList(8);
    final boolean[] gemKnown;
    final int[] gemSerial;

    // ---------------------------------------------------------------- the own tank, as sent last
    int sentHealth;
    int sentMaxHealth;
    long sentExp;
    int sentLevel;
    int sentUnspent;
    final int[] sentPoints = new int[Stat.values().length];
    int sentClass;
    int sentBuff;
    int sentCanChooseBuff;
    long sentClassChoices;
    int sentStatsVersion;
    int sentFlags;
    int sentOwnDroneAlive;
    int sentOwnDroneSpeed;
    /** Per item id: uses left, flags, the tick it is ready, the tick its effect ends; a change sends all items again. */
    final int[] sentItemLeft = new int[Tank.ITEM_SLOTS];
    final int[] sentItemFlags = new int[Tank.ITEM_SLOTS];
    final long[] sentItemReady = new long[Tank.ITEM_SLOTS];
    final long[] sentItemActive = new long[Tank.ITEM_SLOTS];

    // ---------------------------------------------------------------- what waits for the next packet
    /** The next packet is the Welcome packet: after a join and a takeover. */
    boolean welcomePending = true;
    /** The player sent Resync: ViewReset and the full view. */
    boolean resyncPending;
    private final long[] pongs = new long[4];
    private int pongCount;
    /** LifeEnd of a life that ended in this tick. */
    EndedLife lifeEnd;
    /** The last life that ended: sent again in the Welcome packet of a takeover while dead. */
    EndedLife lastLifeEnd;
    /** The newest Input.lastTick: the lag is the tick minus it (game-protocol.md §9). */
    int clientTick = -1;
    /** The low 16 bits of the tick of the last Welcome packet. */
    int welcomeTick;

    public ViewState(int shapes, int gems) {
        shapeKnown = new boolean[shapes];
        shapeSerial = new int[shapes];
        shapeHealth = new int[shapes];
        gemKnown = new boolean[gems];
        gemSerial = new int[gems];
        forgetSelf();
    }

    /** A new connection: the Welcome packet with everything comes next. */
    public void restart() {
        forgetView();
        forgetSelf();
        welcomePending = true;
        resyncPending = false;
        pongCount = 0;
        clientTick = -1;
    }

    public void requestResync() {
        resyncPending = true;
    }

    public void pong(long clientTime) {
        if (pongCount < pongs.length) {
            pongs[pongCount++] = clientTime;
        }
    }

    int pongCount() {
        return pongCount;
    }

    long pongAt(int i) {
        return pongs[i];
    }

    void clearPongs() {
        pongCount = 0;
    }

    public void lifeEnded(EndedLife ended) {
        lifeEnd = ended;
        lastLifeEnd = ended;
    }

    /**
     * Input.lastTick. Ignored until the Welcome packet is sent and while it's older than that packet: a client that sends inputs
     * before its Welcome arrives, or the old numbers of a previous connection, isn't slow.
     */
    public void clientTick(int lastTick) {
        if (!welcomePending && (short) (lastTick - welcomeTick) >= 0) {
            clientTick = lastTick;
        }
    }

    public boolean isWelcomePending() {
        return welcomePending;
    }

    /** Ticks between the room and what the client last received; 0 before the first input. */
    public int lag(long tick) {
        if (clientTick < 0) {
            return 0;
        }
        return Math.max(0, (short) (((int) tick & 0xFFFF) - clientTick));
    }

    void forgetView() {
        Arrays.fill(tankKnown, false);
        Arrays.fill(shapeKnown, false);
        Arrays.fill(gemKnown, false);
        knownShapes.clear();
        knownMines.clear();
    }

    /** Every value of the own tank counts as changed: the next SelfState has all bits. */
    void forgetSelf() {
        sentHealth = -1;
        sentMaxHealth = -1;
        sentExp = -1;
        sentLevel = -1;
        sentUnspent = -1;
        Arrays.fill(sentPoints, -1);
        sentClass = -1;
        sentBuff = -1;
        sentCanChooseBuff = -1;
        sentClassChoices = -1;
        sentStatsVersion = Integer.MIN_VALUE;
        sentFlags = -1;
        sentOwnDroneAlive = 0;
        sentOwnDroneSpeed = -1;
        Arrays.fill(sentItemLeft, -1);
    }
}
