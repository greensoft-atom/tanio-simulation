package io.tanio.gameserver.view;

import io.tanio.game.data.Stat;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.MessageType;
import io.tanio.game.protocol.PacketWriter;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.SelfMessages.ItemState;
import io.tanio.game.protocol.SelfMessages.SelfMotion;
import io.tanio.game.protocol.SelfMessages.SelfState;
import io.tanio.game.protocol.SelfMessages.SelfVolley;
import io.tanio.game.protocol.Values;
import io.tanio.game.protocol.ViewMessages;
import io.tanio.game.protocol.ViewMessages.BulletEnd;
import io.tanio.game.protocol.ViewMessages.Drones;
import io.tanio.game.protocol.ViewMessages.GemEnter;
import io.tanio.game.protocol.ViewMessages.GemLeave;
import io.tanio.game.protocol.ViewMessages.MineBlast;
import io.tanio.game.protocol.ViewMessages.MineEnter;
import io.tanio.game.protocol.ViewMessages.MineLeave;
import io.tanio.game.protocol.ViewMessages.ShapeEnter;
import io.tanio.game.protocol.ViewMessages.ShapeHealth;
import io.tanio.game.protocol.ViewMessages.ShapeLeave;
import io.tanio.game.protocol.ViewMessages.TankEnter;
import io.tanio.game.protocol.ViewMessages.TankLeave;
import io.tanio.game.protocol.ViewMessages.TankUpdate;
import io.tanio.game.protocol.ViewMessages.Volley;
import io.tanio.game.result.EndReason;
import io.tanio.gameserver.sim.ItemSystem;
import io.tanio.gameserver.sim.ProgressionSystem;
import io.tanio.gameserver.world.DroneSwarm;
import io.tanio.gameserver.world.EndedLife;
import io.tanio.gameserver.world.Gems;
import io.tanio.gameserver.world.IntList;
import io.tanio.gameserver.world.Mines;
import io.tanio.gameserver.world.Profile;
import io.tanio.gameserver.world.Shapes;
import io.tanio.gameserver.world.SpatialGrid;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.ViewBox;
import io.tanio.gameserver.world.World;
import io.tanio.gameserver.world.WorldEvents;
import java.util.List;

/**
 * Writes the packet of one player for this tick (realtime-and-rooms.md §5.6): only what is new for this player, in the order of
 * game-protocol.md §7. The first packet of a connection is the Welcome packet with the whole state. No objects are made per
 * packet; the room's {@link PacketWriter} is reused.
 */
public final class PacketBuilder {

    /** Above this lag (1 s), positions and aims go out only every 4th tick (game-protocol.md §9). */
    public static final int SLOW_LAG_TICKS = 20;
    /** Shapes and gems are checked every 4th tick; they stand still. */
    private static final int THINGS_EVERY = 4;

    private final World world;
    private final ProgressionSystem progression;
    private final ItemSystem items;
    private final Leaderboard leaderboard;
    private final RoomInfo room;
    /** the respawn delay of the mode after a death, 0 without one */
    private final long respawnDelayTicks;

    private final IntList tankLeave = new IntList(32);
    private final IntList tankEnter = new IntList(32);
    private final IntList tankUpdate = new IntList(32);
    private final IntList shapeLeave = new IntList(32);
    private final IntList shapeLeaveBy = new IntList(32);
    private final IntList shapeEnter = new IntList(32);
    private final IntList gemLeave = new IntList(8);
    private final IntList gemLeaveBy = new IntList(8);
    private final IntList gemEnter = new IntList(8);
    private final IntList mineLeave = new IntList(8);
    private final IntList mineEnter = new IntList(8);
    private final IntList candidates = new IntList(64);

    private int notice = -1;
    private boolean leaderboardDue;
    private RoomMessages.ModeState modeState;
    private boolean modeStateChanged;

    public PacketBuilder(World world, ProgressionSystem progression, ItemSystem items, Leaderboard leaderboard, RoomInfo room) {
        this.world = world;
        this.progression = progression;
        this.items = items;
        this.leaderboard = leaderboard;
        this.room = room;
        this.respawnDelayTicks = world.rules.isRespawn() ? (long) world.rules.respawnDelaySeconds() * Protocol.TICK_RATE : 0;
    }

    /**
     * What every packet of this tick carries.
     *
     * @param noticeSeconds    the server stops in so many seconds, or −1
     * @param modeState        the state of a match room, in every Welcome packet; null in endless rooms
     * @param modeStateChanged whether it differs from the last one sent: then it goes into every tick packet too
     */
    public void beginTick(int noticeSeconds, boolean leaderboardDue, RoomMessages.ModeState modeState, boolean modeStateChanged) {
        this.notice = noticeSeconds;
        this.leaderboardDue = leaderboardDue;
        this.modeState = modeState;
        this.modeStateChanged = modeStateChanged;
    }

    /** The packet of `own`'s player: the Welcome packet if one is pending, else the tick packet. */
    public void write(PacketWriter w, ViewState v, Tank own) {
        w.reset();
        boolean welcome = v.welcomePending;
        boolean reset = welcome || v.resyncPending;
        if (welcome) {
            v.forgetSelf();
        }
        if (reset) {
            v.forgetView();
        }
        long tick = world.tick;
        boolean thin = !welcome && v.lag(tick) > SLOW_LAG_TICKS && tick % 4 != 0;

        // 1 Tick, Pong, Notice (the Welcome packet replaces the first tick packet; in Maze its Walls follow the Welcome)
        if (welcome) {
            new RoomMessages.Welcome(Protocol.VERSION, Protocol.TICK_RATE, tick, room.getModeId(), room.getMapHalfSize(), room.getRoomId(),
                    own.id, room.getGraceSeconds(), room.getGameDataVersion(), own.profile.getClassMask(), own.team, room.getBases())
                    .write(w);
            if (room.getWalls() != null) {
                room.getWalls().write(w);
            }
        } else {
            RoomMessages.Tick.write(w, tick, own.inputs.ackSeq());
            for (int i = 0; i < v.pongCount(); i++) {
                RoomMessages.Pong.write(w, v.pongAt(i));
            }
            if (notice >= 0) {
                w.begin(MessageType.NOTICE).u8(Codes.NOTICE_SERVER_STOP).u16(notice).end();
            }
        }
        v.clearPongs();
        // 2 ViewReset
        if (reset) {
            w.begin(MessageType.VIEW_RESET).end();
        }
        // 3 RosterAdd: everybody after a reset, else who joined
        if (welcome) {
            rosterAdd(w, world.tankIds, -1);
        } else if (reset) {
            rosterAddAll(w);
        } else {
            rosterAdd(w, world.events.joined, own.id);
        }

        decideTanks(v, own, reset);
        boolean things = reset || (tick + own.id) % THINGS_EVERY == 0;
        decideShapes(v, own, things);
        decideGems(v, own, things);
        decideMines(v, own);

        // 4 leaves
        writeIds(w, MessageType.TANK_LEAVE, tankLeave);
        writeLeaves(w, MessageType.SHAPE_LEAVE, shapeLeave, shapeLeaveBy, true);
        writeLeaves(w, MessageType.GEM_LEAVE, gemLeave, gemLeaveBy, false);
        mineLeaves(w);
        // 5 enters
        tankEnters(w, v);
        if (welcome && own.alive && own.drones.places > 0) {
            dronesWithPlaces(w, own);
            v.sentOwnDroneAlive = own.drones.aliveMask;
            v.sentOwnDroneSpeed = droneSpeed(own);
        }
        shapeEnters(w, v);
        gemEnters(w, v);
        mineEnters(w, v);
        // 6 updates
        tankUpdates(w, v, thin);
        shapeHealth(w, v);
        droneChanges(w, v, own, welcome);
        // 7 events
        if (!welcome) {
            volleys(w, v, own);
            bulletEnds(w, v, own);
            blasts(w, own);
            deaths(w);
            teamChanges(w);
            chats(w, own);
        }
        // 8 the own tank
        if (welcome) {
            selfState(w, v, own);
            if (own.alive) {
                selfMotion(w, own);
                w.begin(MessageType.LIFE_START).u8(own.startLevel).end();
            } else if (v.lastLifeEnd != null) {
                lifeEnd(w, v.lastLifeEnd, respawnSeconds(v.lastLifeEnd, own));
            }
            v.lifeEnd = null;
            // 9 ModeState: after the roster, so every dominator it names is known
            if (modeState != null) {
                modeState.write(w);
            }
        } else {
            if (own.alive && !thin) {
                selfMotion(w, own);
            }
            selfState(w, v, own);
            selfVolleys(w, own);
            if (v.lifeEnd != null) {
                lifeEnd(w, v.lifeEnd, respawnSeconds(v.lifeEnd, own));
                v.lifeEnd = null;
            }
            if (own.alive && world.events.lifeStarted.contains(own.id)) {
                w.begin(MessageType.LIFE_START).u8(own.startLevel).end();
            }
            // 9, 10
            if (leaderboardDue) {
                leaderboard(w, own);
            }
            if (modeStateChanged) {
                modeState.write(w);
            }
            writeIds(w, MessageType.ROSTER_REMOVE, world.events.left);
        }
        if (welcome) {
            v.welcomeTick = (int) tick & 0xFFFF;
        }
        v.welcomePending = false;
        v.resyncPending = false;
    }

    // ---------------------------------------------------------------- deciding what is in view

    private void decideTanks(ViewState v, Tank own, boolean reset) {
        tankLeave.clear();
        tankEnter.clear();
        tankUpdate.clear();
        if (!reset) {
            WorldEvents events = world.events;
            for (int i = 0; i < events.left.size(); i++) {
                int id = events.left.get(i);
                if (v.tankKnown[id]) {
                    v.tankKnown[id] = false;
                    tankLeave.add(id);
                }
            }
        }
        double factor = own.tankClass.getViewFactor();
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (tank == own) {
                continue;
            }
            boolean known = v.tankKnown[tank.id];
            boolean visible = tank.alive && items.sees(own, tank)
                    && ViewBox.contains(tank.x, tank.z, own.x, own.z, factor, known ? ViewBox.LEAVE_MARGIN : 0);
            if (known && !visible) {
                v.tankKnown[tank.id] = false;
                tankLeave.add(tank.id);
            } else if (!known && visible) {
                tankEnter.add(tank.id);
            } else if (known) {
                tankUpdate.add(tank.id);
            }
        }
    }

    private void decideShapes(ViewState v, Tank own, boolean check) {
        shapeLeave.clear();
        shapeLeaveBy.clear();
        shapeEnter.clear();
        Shapes shapes = world.shapes;
        WorldEvents events = world.events;
        for (int i = 0; i < events.shapeDestroyed.size(); i++) {
            int slot = events.shapeDestroyed.get(i);
            if (v.shapeKnown[slot]) {
                forgetShape(v, slot);
                shapeLeave.add(slot);
                shapeLeaveBy.add(events.shapeDestroyedBy.get(i));
            }
        }
        if (!check) {
            return;
        }
        double factor = own.tankClass.getViewFactor();
        for (int i = v.knownShapes.size() - 1; i >= 0; i--) {
            int slot = v.knownShapes.get(i);
            if (shapes.serial[slot] != v.shapeSerial[slot]
                    || !ViewBox.contains(shapes.x[slot], shapes.z[slot], own.x, own.z, factor, ViewBox.LEAVE_MARGIN)) {
                forgetShape(v, slot);
                shapeLeave.add(slot);
                shapeLeaveBy.add(0);
            }
        }
        candidates.clear();
        world.refreshStaticGrid();
        world.staticGrid.query(own.x - ViewBox.SIDE * factor, own.z - ViewBox.BEHIND * factor, own.x + ViewBox.SIDE * factor,
                own.z + ViewBox.AHEAD * factor, candidates);
        for (int i = 0; i < candidates.size(); i++) {
            int ref = candidates.get(i);
            int slot = SpatialGrid.index(ref);
            if (SpatialGrid.kind(ref) == SpatialGrid.SHAPE && !v.shapeKnown[slot] && shapes.isThere(slot)
                    && ViewBox.contains(shapes.x[slot], shapes.z[slot], own.x, own.z, factor, 0)) {
                shapeEnter.add(slot);
            }
        }
    }

    private static void forgetShape(ViewState v, int slot) {
        v.shapeKnown[slot] = false;
        v.knownShapes.remove(slot);
    }

    private void decideGems(ViewState v, Tank own, boolean check) {
        gemLeave.clear();
        gemLeaveBy.clear();
        gemEnter.clear();
        Gems gems = world.gems;
        WorldEvents events = world.events;
        for (int i = 0; i < events.gemTaken.size(); i++) {
            int slot = events.gemTaken.get(i);
            if (v.gemKnown[slot]) {
                v.gemKnown[slot] = false;
                gemLeave.add(slot);
                gemLeaveBy.add(events.gemTakenBy.get(i));
            }
        }
        if (!check) {
            return;
        }
        double factor = own.tankClass.getViewFactor();
        for (int slot = 0; slot < gems.count(); slot++) {
            boolean there = gems.isThere(slot);
            if (v.gemKnown[slot]) {
                if (!there || gems.serial[slot] != v.gemSerial[slot]
                        || !ViewBox.contains(gems.x[slot], gems.z[slot], own.x, own.z, factor, ViewBox.LEAVE_MARGIN)) {
                    v.gemKnown[slot] = false;
                    gemLeave.add(slot);
                    gemLeaveBy.add(0);
                }
            } else if (there && ViewBox.contains(gems.x[slot], gems.z[slot], own.x, own.z, factor, 0)) {
                gemEnter.add(slot);
            }
        }
    }

    /**
     * Mines every tick: they are few, and whether one may be seen changes with a scope. A known mine that ran out, exploded or may
     * no longer be seen leaves.
     */
    private void decideMines(ViewState v, Tank own) {
        mineLeave.clear();
        mineEnter.clear();
        Mines mines = world.mines;
        double factor = own.tankClass.getViewFactor();
        for (int i = v.knownMines.size() - 1; i >= 0; i--) {
            int id = v.knownMines.get(i);
            int slot = mines.slotOf(id);
            if (slot < 0 || !items.seesMine(own, slot)
                    || !ViewBox.contains(mines.x[slot], mines.z[slot], own.x, own.z, factor, ViewBox.LEAVE_MARGIN)) {
                v.knownMines.remove(id);
                mineLeave.add(id);
            }
        }
        for (int slot = 0; slot < mines.size(); slot++) {
            if (!v.knownMines.contains(mines.id[slot]) && items.seesMine(own, slot)
                    && ViewBox.contains(mines.x[slot], mines.z[slot], own.x, own.z, factor, 0)) {
                mineEnter.add(slot);
            }
        }
    }

    // ---------------------------------------------------------------- writing

    private void rosterAdd(PacketWriter w, IntList ids, int except) {
        w.begin(MessageType.ROSTER_ADD);
        w.beginList();
        int count = 0;
        for (int i = 0; i < ids.size(); i++) {
            Tank tank = world.tank(ids.get(i));
            if (tank != null && tank.id != except) {
                rosterEntry(w, tank);
                count++;
            }
        }
        endList(w, count);
    }

    /**
     * After Resync (ViewReset forgets the roster too): every tank, and the tanks that left in this tick, so that a TankDeath of this
     * packet still has its name; their RosterRemove comes last, as always.
     */
    private void rosterAddAll(PacketWriter w) {
        w.begin(MessageType.ROSTER_ADD);
        w.beginList();
        for (int i = 0; i < world.tankIds.size(); i++) {
            rosterEntry(w, world.tanks[world.tankIds.get(i)]);
        }
        List<Tank> left = world.events.leftTanks;
        for (int i = 0; i < left.size(); i++) {
            rosterEntry(w, left.get(i));
        }
        endList(w, world.tankIds.size() + left.size());
    }

    private static void rosterEntry(PacketWriter w, Tank tank) {
        Profile p = tank.profile;
        int flags = (p.isBot() ? RoomMessages.RosterEntry.FLAG_BOT : 0) | (tank.dominator ? RoomMessages.RosterEntry.FLAG_DOMINATOR : 0);
        w.beginItem();
        w.u8(tank.id).u32(p.getAccountId()).str(p.getNickname()).u16(p.getTag()).u8(flags).u8(tank.team).u8(Math.min(255, p.getStars()))
                .str(p.getAvatar()).str(p.getCannonShape()).str(p.getSkin()).str(p.getGuildTag());
        w.endItem();
    }

    private void tankEnters(PacketWriter w, ViewState v) {
        if (tankEnter.isEmpty()) {
            return;
        }
        TankEnter.begin(w);
        for (int i = 0; i < tankEnter.size(); i++) {
            Tank tank = world.tanks[tankEnter.get(i)];
            int id = tank.id;
            v.tankKnown[id] = true;
            v.tankX[id] = Values.pos(tank.x);
            v.tankZ[id] = Values.pos(tank.z);
            v.tankAim[id] = aim8(tank);
            v.tankHealth[id] = health8(tank);
            v.tankLevel[id] = tank.level;
            v.tankClass[id] = tank.tankClass.getIndex();
            v.tankFlags[id] = flags(tank);
            TankEnter.item(w, id, v.tankX[id], v.tankZ[id], v.tankAim[id], v.tankClass[id], v.tankLevel[id], v.tankHealth[id],
                    v.tankFlags[id]);
        }
        TankEnter.end(w, tankEnter.size());
        for (int i = 0; i < tankEnter.size(); i++) {
            Tank tank = world.tanks[tankEnter.get(i)];
            v.droneAlive[tank.id] = tank.drones.aliveMask;
            v.droneSpeed[tank.id] = droneSpeed(tank);
            if (tank.drones.places > 0) {
                dronesWithPlaces(w, tank);
            }
        }
    }

    /** Drones of a tank with the places of the living ones, relative to the tank, in bit order. */
    private static void dronesWithPlaces(PacketWriter w, Tank tank) {
        DroneSwarm d = tank.drones;
        w.begin(MessageType.DRONES).u8(tank.id).u16(d.aliveMask).u16(droneSpeed(tank)).u8(Integer.bitCount(d.aliveMask));
        for (int place = 0; place < d.places; place++) {
            if (d.isAlive(place)) {
                w.i8(Values.droneOffset(d.relX[place])).i8(Values.droneOffset(d.relZ[place]));
            }
        }
        w.end();
    }

    private void tankUpdates(PacketWriter w, ViewState v, boolean thin) {
        if (tankUpdate.isEmpty()) {
            return;
        }
        TankUpdate.begin(w);
        int count = 0;
        for (int i = 0; i < tankUpdate.size(); i++) {
            Tank tank = world.tanks[tankUpdate.get(i)];
            int id = tank.id;
            int mask = 0;
            int x = Values.pos(tank.x);
            int z = Values.pos(tank.z);
            int dx = 0;
            int dz = 0;
            if (!thin && (x != v.tankX[id] || z != v.tankZ[id])) {
                if (Values.fitsSmallMove(v.tankX[id], x) && Values.fitsSmallMove(v.tankZ[id], z)) {
                    mask |= TankUpdate.SMALL_MOVE;
                    dx = x - v.tankX[id];
                    dz = z - v.tankZ[id];
                } else {
                    mask |= TankUpdate.MOVE;
                }
                v.tankX[id] = x;
                v.tankZ[id] = z;
            }
            int aim = aim8(tank);
            if (!thin && aim != v.tankAim[id]) {
                mask |= TankUpdate.AIM;
                v.tankAim[id] = aim;
            }
            int health = health8(tank);
            if (health != v.tankHealth[id]) {
                mask |= TankUpdate.HEALTH;
                v.tankHealth[id] = health;
            }
            if (tank.level != v.tankLevel[id]) {
                mask |= TankUpdate.LEVEL;
                v.tankLevel[id] = tank.level;
            }
            if (tank.tankClass.getIndex() != v.tankClass[id]) {
                mask |= TankUpdate.CLASS;
                v.tankClass[id] = tank.tankClass.getIndex();
            }
            int flags = flags(tank);
            if (flags != v.tankFlags[id]) {
                mask |= TankUpdate.FLAGS;
                v.tankFlags[id] = flags;
            }
            if (mask != 0) {
                TankUpdate.item(w, id, mask, dx, dz, x, z, aim, health, tank.level, tank.tankClass.getIndex(), flags);
                count++;
            }
        }
        TankUpdate.end(w, count);
    }

    private void droneChanges(PacketWriter w, ViewState v, Tank own, boolean welcome) {
        for (int i = 0; i < tankUpdate.size(); i++) {
            Tank tank = world.tanks[tankUpdate.get(i)];
            int alive = tank.drones.aliveMask;
            int speed = droneSpeed(tank);
            if (alive != v.droneAlive[tank.id] || tank.drones.places > 0 && speed != v.droneSpeed[tank.id]) {
                v.droneAlive[tank.id] = alive;
                v.droneSpeed[tank.id] = speed;
                Drones.writeChange(w, tank.id, alive, speed);
            }
        }
        if (welcome || !own.alive) {
            return;
        }
        int alive = own.drones.aliveMask;
        int speed = droneSpeed(own);
        if (alive != v.sentOwnDroneAlive || own.drones.places > 0 && speed != v.sentOwnDroneSpeed) {
            v.sentOwnDroneAlive = alive;
            v.sentOwnDroneSpeed = speed;
            Drones.writeChange(w, own.id, alive, speed);
        }
    }

    private void shapeEnters(PacketWriter w, ViewState v) {
        if (shapeEnter.isEmpty()) {
            return;
        }
        Shapes shapes = world.shapes;
        ShapeEnter.begin(w);
        for (int i = 0; i < shapeEnter.size(); i++) {
            int slot = shapeEnter.get(i);
            v.shapeKnown[slot] = true;
            v.shapeSerial[slot] = shapes.serial[slot];
            v.shapeHealth[slot] = Values.frac8(shapes.healthShare(slot));
            v.knownShapes.add(slot);
            ShapeEnter.item(w, slot, shapes.type[slot].getIndex(), Values.pos(shapes.x[slot]), Values.pos(shapes.z[slot]),
                    v.shapeHealth[slot]);
        }
        ShapeEnter.end(w, shapeEnter.size());
    }

    private void shapeHealth(PacketWriter w, ViewState v) {
        IntList hit = world.events.shapeHit;
        if (hit.isEmpty()) {
            return;
        }
        Shapes shapes = world.shapes;
        ShapeHealth.begin(w);
        int count = 0;
        for (int i = 0; i < hit.size(); i++) {
            int slot = hit.get(i);
            if (!v.shapeKnown[slot] || !shapes.isThere(slot)) {
                continue;
            }
            int health = Values.frac8(shapes.healthShare(slot));
            if (health != v.shapeHealth[slot]) {
                v.shapeHealth[slot] = health;
                ShapeHealth.item(w, slot, health);
                count++;
            }
        }
        ShapeHealth.end(w, count);
    }

    private void gemEnters(PacketWriter w, ViewState v) {
        if (gemEnter.isEmpty()) {
            return;
        }
        Gems gems = world.gems;
        GemEnter.begin(w);
        for (int i = 0; i < gemEnter.size(); i++) {
            int slot = gemEnter.get(i);
            v.gemKnown[slot] = true;
            v.gemSerial[slot] = gems.serial[slot];
            GemEnter.item(w, slot, Values.pos(gems.x[slot]), Values.pos(gems.z[slot]));
        }
        GemEnter.end(w, gemEnter.size());
    }

    private void mineLeaves(PacketWriter w) {
        if (mineLeave.isEmpty()) {
            return;
        }
        MineLeave.begin(w);
        for (int i = 0; i < mineLeave.size(); i++) {
            MineLeave.item(w, mineLeave.get(i));
        }
        MineLeave.end(w, mineLeave.size());
    }

    private void mineEnters(PacketWriter w, ViewState v) {
        if (mineEnter.isEmpty()) {
            return;
        }
        Mines mines = world.mines;
        MineEnter.begin(w);
        for (int i = 0; i < mineEnter.size(); i++) {
            int slot = mineEnter.get(i);
            v.knownMines.add(mines.id[slot]);
            int armIn = (int) Math.min(255, Math.max(0, mines.armTick[slot] - world.tick));
            MineEnter.item(w, mines.id[slot], mines.owner[slot].id, Values.pos(mines.x[slot]), Values.pos(mines.z[slot]), armIn);
        }
        MineEnter.end(w, mineEnter.size());
    }

    private void volleys(PacketWriter w, ViewState v, Tank own) {
        WorldEvents e = world.events;
        double factor = own.tankClass.getViewFactor();
        for (int i = 0; i < e.volleyTank.size(); i++) {
            if (e.volleyTank.get(i) == own.id) {
                continue;
            }
            double x = Values.posToUnits(e.volleyX.get(i));
            double z = Values.posToUnits(e.volleyZ.get(i));
            if (ViewBox.contains(x, z, own.x, own.z, factor, e.volleyRange.get(i))) {
                Volley.write(w, e.volleyTank.get(i), e.volleyClass.get(i), e.volleyLevel.get(i), e.volleyFirstBullet.get(i),
                        e.volleyX.get(i), e.volleyZ.get(i), e.volleyAim.get(i), e.volleySpeed.get(i));
            }
        }
    }

    private void bulletEnds(PacketWriter w, ViewState v, Tank own) {
        WorldEvents e = world.events;
        if (e.bulletEndId.isEmpty()) {
            return;
        }
        double factor = own.tankClass.getViewFactor();
        BulletEnd.begin(w);
        int count = 0;
        for (int i = 0; i < e.bulletEndId.size(); i++) {
            if (ViewBox.contains(e.bulletEndX.get(i), e.bulletEndZ.get(i), own.x, own.z, factor, e.bulletEndRange.get(i))) {
                BulletEnd.item(w, e.bulletEndId.get(i));
                count++;
            }
        }
        BulletEnd.end(w, count);
    }

    /** A blast to everybody who has its place in view, also when the mine was hidden: the blast itself is seen. */
    private void blasts(PacketWriter w, Tank own) {
        WorldEvents e = world.events;
        double factor = own.tankClass.getViewFactor();
        double margin = world.battle.getEquipment().getMineBlastRadius();
        for (int i = 0; i < e.blastOwner.size(); i++) {
            if (ViewBox.contains(Values.posToUnits(e.blastX.get(i)), Values.posToUnits(e.blastZ.get(i)), own.x, own.z, factor, margin)) {
                MineBlast.write(w, e.blastOwner.get(i), e.blastX.get(i), e.blastZ.get(i));
            }
        }
    }

    /** Tag: who is on another team now, with its team of now (D176); the roster of a Welcome has the teams already. */
    private void teamChanges(PacketWriter w) {
        IntList changed = world.events.teamChanged;
        if (changed.isEmpty()) {
            return;
        }
        RoomMessages.TeamChange.begin(w);
        int count = 0;
        for (int i = 0; i < changed.size(); i++) {
            Tank tank = world.tank(changed.get(i));
            if (tank != null) {
                RoomMessages.TeamChange.item(w, tank.id, tank.team);
                count++;
            }
        }
        RoomMessages.TeamChange.end(w, count);
    }

    private void deaths(PacketWriter w) {
        WorldEvents e = world.events;
        for (int i = 0; i < e.deathVictim.size(); i++) {
            RoomMessages.TankDeath.write(w, e.deathVictim.get(i), e.deathKillerKind.get(i), e.deathKiller.get(i));
        }
    }

    /**
     * Quick chat to everyone, or only to the speaker's team (its own included); emotes to everyone; battle commands to the guild mates
     * of the sender on its team, the sender too (game-protocol.md §5.1).
     */
    private void chats(PacketWriter w, Tank own) {
        WorldEvents e = world.events;
        for (int i = 0; i < e.chatTank.size(); i++) {
            if (e.chatChannel.get(i) == Codes.CHANNEL_ROOM || e.chatTeam.get(i) == own.team) {
                w.begin(MessageType.CHAT).u8(e.chatTank.get(i)).u8(e.chatChannel.get(i)).u16(e.chatPhrase.get(i)).end();
            }
        }
        for (int i = 0; i < e.emoteTank.size(); i++) {
            w.begin(MessageType.TANK_EMOTE).u8(e.emoteTank.get(i)).u16(e.emoteId.get(i)).end();
        }
        Long guild = own.profile.getGuildId();
        for (int i = 0; guild != null && i < e.orderTank.size(); i++) {
            if (e.orderTeam.get(i) == own.team && guild.equals(e.orderGuild.get(i))) {
                w.begin(MessageType.GUILD_ORDER).u8(e.orderTank.get(i)).u8(e.orderCommand.get(i)).u8(e.orderFlags.get(i))
                        .i16(e.orderX.get(i)).i16(e.orderZ.get(i)).end();
            }
        }
    }

    private static void selfMotion(PacketWriter w, Tank own) {
        SelfMotion.write(w, own.x, own.z, own.vx, own.vz, (int) Math.min(0xFFFF, Math.floor(own.fireClock * 1000 + 1e-6)));
    }

    /** SelfState with the groups that changed since the last one (game-protocol.md §6.2). */
    private void selfState(PacketWriter w, ViewState v, Tank own) {
        int health = (int) Math.min(0xFFFF, Math.max(0, Math.ceil(own.health - 1e-9)));
        int maxHealth = (int) Math.min(0xFFFF, Math.ceil(own.maxHealth - 1e-9));
        long exp = (long) Math.floor(own.exp);
        boolean pointsChanged = own.unspent != v.sentUnspent;
        for (int s = 0; s < own.points.length && !pointsChanged; s++) {
            pointsChanged = own.points[s] != v.sentPoints[s];
        }
        int canChooseBuff = progression.canChooseBuff(own) ? 1 : 0;
        long choices = progression.classChoices(own);
        int flags = (own.protectedNow ? SelfState.FLAG_PROTECTED : 0) | (own.idle ? SelfState.FLAG_IDLE : 0);
        int mask = 0;
        if (health != v.sentHealth || maxHealth != v.sentMaxHealth) {
            mask |= SelfState.HEALTH;
        }
        if (exp != v.sentExp || own.level != v.sentLevel) {
            mask |= SelfState.EXP;
        }
        if (pointsChanged) {
            mask |= SelfState.SKILL_POINTS;
        }
        if (own.tankClass.getIndex() != v.sentClass) {
            mask |= SelfState.CLASS;
        }
        if (own.buff != v.sentBuff || canChooseBuff != v.sentCanChooseBuff) {
            mask |= SelfState.BUFF;
        }
        if (choices != v.sentClassChoices) {
            mask |= SelfState.CLASS_CHOICE;
        }
        if (own.statsVersion != v.sentStatsVersion) {
            mask |= SelfState.STATS;
        }
        if (flags != v.sentFlags) {
            mask |= SelfState.FLAGS;
        }
        if (own.itemsOffered != 0 && itemsChanged(v, own)) {
            mask |= SelfState.ITEMS;
        }
        if (mask == 0) {
            return;
        }
        w.begin(MessageType.SELF_STATE).u16(mask);
        if ((mask & SelfState.HEALTH) != 0) {
            w.u16(health).u16(maxHealth);
            v.sentHealth = health;
            v.sentMaxHealth = maxHealth;
        }
        if ((mask & SelfState.EXP) != 0) {
            w.vu(Math.min(0xFFFFFFFFL, exp)).u8(own.level);
            v.sentExp = exp;
            v.sentLevel = own.level;
        }
        if ((mask & SelfState.SKILL_POINTS) != 0) {
            w.u8(own.unspent);
            for (int s = 0; s < own.points.length; s++) {
                w.u8(own.points[s]);
                v.sentPoints[s] = own.points[s];
            }
            v.sentUnspent = own.unspent;
        }
        if ((mask & SelfState.CLASS) != 0) {
            w.u8(own.tankClass.getIndex());
            v.sentClass = own.tankClass.getIndex();
        }
        if ((mask & SelfState.BUFF) != 0) {
            w.u8(own.buff).u8(canChooseBuff);
            v.sentBuff = own.buff;
            v.sentCanChooseBuff = canChooseBuff;
        }
        if ((mask & SelfState.CLASS_CHOICE) != 0) {
            w.u8(Long.bitCount(choices));
            for (int c = 0; c < 64; c++) {
                if ((choices & 1L << c) != 0) {
                    w.u8(c);
                }
            }
            v.sentClassChoices = choices;
        }
        if ((mask & SelfState.STATS) != 0) {
            for (Stat stat : Stat.values()) {
                w.f32(own.stat(stat));
            }
            w.f32(own.speedLimit).f32(own.scale);
            v.sentStatsVersion = own.statsVersion;
        }
        if ((mask & SelfState.FLAGS) != 0) {
            w.u8(flags);
            v.sentFlags = flags;
        }
        if ((mask & SelfState.ITEMS) != 0) {
            writeItems(w, v, own);
        }
        w.end();
    }

    /**
     * Whether an item state changed. The times are compared as ticks of the room: a countdown that runs as sent changes nothing,
     * the client counts it down itself.
     */
    private boolean itemsChanged(ViewState v, Tank own) {
        for (int item = 1; item < Tank.ITEM_SLOTS; item++) {
            if ((own.itemsOffered & 1 << item) != 0 && (own.itemsLeft[item] != v.sentItemLeft[item]
                    || itemFlags(own, item) != v.sentItemFlags[item] || own.itemReadyTick[item] != v.sentItemReady[item]
                    || activeEnd(own, item) != v.sentItemActive[item])) {
                return true;
            }
        }
        return false;
    }

    /** Every offered item, in id order. */
    private void writeItems(PacketWriter w, ViewState v, Tank own) {
        long tick = world.tick;
        w.u8(Integer.bitCount(own.itemsOffered));
        for (int item = 1; item < Tank.ITEM_SLOTS; item++) {
            if ((own.itemsOffered & 1 << item) == 0) {
                continue;
            }
            int left = own.itemsLeft[item];
            int itemFlags = itemFlags(own, item);
            long ready = own.itemReadyTick[item];
            long active = activeEnd(own, item);
            SelfState.writeItem(w, item, left, itemFlags, Math.max(0, ready - tick), Math.max(0, active - tick));
            v.sentItemLeft[item] = left;
            v.sentItemFlags[item] = itemFlags;
            v.sentItemReady[item] = ready;
            v.sentItemActive[item] = active;
        }
    }

    private int itemFlags(Tank own, int item) {
        return items.blocked(own, item) ? ItemState.FLAG_BLOCKED : 0;
    }

    /** The tick the item's effect ends: camouflage and scope; 0 for the others or when it isn't on. */
    private static long activeEnd(Tank own, int item) {
        if (item == Codes.ITEM_CAMOUFLAGE) {
            return own.camouflaged ? own.camouflageEndTick : 0;
        }
        return item == Codes.ITEM_SCOPE ? own.scopeEndTick : 0;
    }

    private void selfVolleys(PacketWriter w, Tank own) {
        WorldEvents e = world.events;
        for (int i = 0; i < e.volleyTank.size(); i++) {
            if (e.volleyTank.get(i) == own.id) {
                SelfVolley.write(w, e.volleySeq.get(i), e.volleyFirstBullet.get(i), e.volleyX.get(i), e.volleyZ.get(i),
                        e.volleyAim.get(i), e.volleySpeed.get(i));
            }
        }
    }

    /**
     * LifeEnd.respawnSeconds: what is left of the delay before a Respawn works, also in the Welcome after a reconnect. 0 for a life
     * that the match ended or started: the next one needs no Respawn.
     */
    private int respawnSeconds(EndedLife life, Tank own) {
        if (respawnDelayTicks == 0 || life.getReason() == EndReason.MATCH_END || life.getReason() == EndReason.MATCH_START) {
            return 0;
        }
        long left = Math.max(0, own.deathTick + respawnDelayTicks - world.tick);
        return (int) ((left + Protocol.TICK_RATE - 1) / Protocol.TICK_RATE);
    }

    private static void lifeEnd(PacketWriter w, EndedLife life, int respawnSeconds) {
        w.begin(MessageType.LIFE_END).u8(life.getReason().code()).u8(life.getKillerKind()).u8(life.getKillerTankId())
                .vu(Math.min(0xFFFFFFFFL, life.getScore())).vu(Math.min(0xFFFFFFFFL, life.getEarned()))
                .u16(Math.min(0xFFFF, life.getKills())).u16(Math.min(0xFFFF, life.getBotKills())).u16(Math.min(0xFFFF, life.getShapes()))
                .u16(Math.min(0xFFFF, life.getGems())).u32(Math.min(0xFFFFFFFFL, life.getActiveSeconds())).u8(life.getMaxLevel())
                .u8(life.getRespawnLevel()).u8(respawnSeconds).end();
    }

    private void leaderboard(PacketWriter w, Tank own) {
        w.begin(MessageType.LEADERBOARD).u8(leaderboard.rows());
        for (int row = 0; row < leaderboard.rows(); row++) {
            Tank tank = world.tanks[leaderboard.tankAt(row)];
            w.u8(tank.id).vu(Math.min(0xFFFFFFFFL, Leaderboard.score(tank)));
        }
        w.u8(leaderboard.rankOf(own.id)).vu(own.alive ? Math.min(0xFFFFFFFFL, Leaderboard.score(own)) : 0).end();
    }

    private static void writeIds(PacketWriter w, int type, IntList ids) {
        if (ids.isEmpty()) {
            return;
        }
        w.begin(type);
        w.beginList();
        for (int i = 0; i < ids.size(); i++) {
            w.u8(ids.get(i));
        }
        w.endList(ids.size());
        w.end();
    }

    private static void writeLeaves(PacketWriter w, int type, IntList ids, IntList by, boolean u16Ids) {
        if (ids.isEmpty()) {
            return;
        }
        w.begin(type);
        w.beginList();
        for (int i = 0; i < ids.size(); i++) {
            if (u16Ids) {
                w.u16(ids.get(i));
            } else {
                w.u8(ids.get(i));
            }
            w.u8(by.get(i));
        }
        w.endList(ids.size());
        w.end();
    }

    private static void endList(PacketWriter w, int count) {
        if (count == 0) {
            w.cancel();
        } else {
            w.endList(count);
            w.end();
        }
    }

    /** ang16 → ang8, rounded like {@link Values#ang8}. */
    private static int aim8(Tank tank) {
        return ((tank.aim + 128) >> 8) & 0xFF;
    }

    private static int health8(Tank tank) {
        return Values.frac8(tank.maxHealth > 0 ? tank.health / tank.maxHealth : 0);
    }

    private static int flags(Tank tank) {
        return (tank.protectedNow ? ViewMessages.TANK_FLAG_PROTECTED : 0) | (tank.firing ? ViewMessages.TANK_FLAG_FIRING : 0)
                | (tank.camouflaged ? ViewMessages.TANK_FLAG_CAMOUFLAGED : 0);
    }

    private static int droneSpeed(Tank tank) {
        return tank.drones.places == 0 ? 0 : Values.speed16(Math.max(0, Math.min(255, tank.stat(Stat.BULLET_SPEED))));
    }
}
