package io.tanio.game.protocol;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.Value;

/**
 * Server messages about what you see (game-protocol.md §5.3). List messages have static methods for the game-server:
 * {@code begin(w)}, one {@code item(w, …)} per entry, then {@code end(w, count)}; with count 0 the message disappears.
 */
public final class ViewMessages {

    public static final int TANK_FLAG_PROTECTED = 1;
    public static final int TANK_FLAG_FIRING = 2;
    /** Camouflaged: only teammates and players with a Detection Scope near it get the tank (economy-and-shop.md §4.1). */
    public static final int TANK_FLAG_CAMOUFLAGED = 4;

    private ViewMessages() {
    }

    private static void beginList(PacketWriter w, int type) {
        w.begin(type);
        w.beginList();
    }

    /** Tanks that came into your view or spawned there. */
    @Value
    public static class TankEnter implements ServerMessage {
        List<TankEntry> tanks;

        public static void begin(PacketWriter w) {
            beginList(w, MessageType.TANK_ENTER);
        }

        public static void item(PacketWriter w, int id, int x, int z, int aim, int classId, int level, int health, int flags) {
            w.beginItem();
            w.u8(id).i16(x).i16(z).u8(aim).u8(classId).u8(level).u8(health).u8(flags);
            w.endItem();
        }

        public static void end(PacketWriter w, int count) {
            Lists.end(w, count);
        }

        static TankEnter read(PacketReader r) {
            int n = r.count();
            List<TankEntry> tanks = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                int outer = r.beginItem();
                tanks.add(new TankEntry(r.u8(), r.i16(), r.i16(), r.u8(), r.u8(), r.u8(), r.u8(), r.u8()));
                r.endItem(outer);
            }
            return new TankEnter(Collections.unmodifiableList(tanks));
        }

        @Override
        public int type() {
            return MessageType.TANK_ENTER;
        }

        @Override
        public void write(PacketWriter w) {
            begin(w);
            tanks.forEach(t -> item(w, t.id, t.x, t.z, t.aim, t.classId, t.level, t.health, t.flags));
            end(w, tanks.size());
        }
    }

    @Value
    public static class TankEntry {
        int id;
        /** pos */
        int x;
        int z;
        /** ang8 */
        int aim;
        int classId;
        int level;
        /** frac8 */
        int health;
        /** TANK_FLAG_PROTECTED, TANK_FLAG_FIRING, TANK_FLAG_CAMOUFLAGED */
        int flags;
    }

    /** Tanks of your view that changed this tick (game-protocol.md §6.1). */
    @Value
    public static class TankUpdate implements ServerMessage {
        public static final int SMALL_MOVE = 1;
        public static final int MOVE = 1 << 1;
        public static final int AIM = 1 << 2;
        public static final int HEALTH = 1 << 3;
        public static final int LEVEL = 1 << 4;
        public static final int CLASS = 1 << 5;
        public static final int FLAGS = 1 << 6;
        /** Fields of later versions: vu size, then bytes. Never written by version 1. */
        public static final int EXTENSION = 1 << 7;

        List<TankChange> tanks;

        public static void begin(PacketWriter w) {
            beginList(w, MessageType.TANK_UPDATE);
        }

        /**
         * One tank. Only the fields of the mask are written, in bit order; the others are ignored.
         *
         * @param dx  with dz: the small move against the last position sent to this player, in 1/64 u
         * @param x   with z: the new position (pos), when the move is too large for dx and dz
         */
        public static void item(PacketWriter w, int id, int mask, int dx, int dz, int x, int z, int aim, int health, int level,
                int classId, int flags) {
            if ((mask & SMALL_MOVE) != 0 && (mask & MOVE) != 0 || (mask & EXTENSION) != 0) {
                throw new IllegalArgumentException("a small and a large move together, or the extension bit");
            }
            w.u8(id).u8(mask);
            if ((mask & SMALL_MOVE) != 0) {
                w.i8(dx).i8(dz);
            }
            if ((mask & MOVE) != 0) {
                w.i16(x).i16(z);
            }
            if ((mask & AIM) != 0) {
                w.u8(aim);
            }
            if ((mask & HEALTH) != 0) {
                w.u8(health);
            }
            if ((mask & LEVEL) != 0) {
                w.u8(level);
            }
            if ((mask & CLASS) != 0) {
                w.u8(classId);
            }
            if ((mask & FLAGS) != 0) {
                w.u8(flags);
            }
        }

        public static void end(PacketWriter w, int count) {
            Lists.end(w, count);
        }

        static TankUpdate read(PacketReader r) {
            int n = r.count();
            List<TankChange> tanks = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                int id = r.u8();
                int mask = r.u8();
                Integer dx = null;
                Integer dz = null;
                Integer x = null;
                Integer z = null;
                if ((mask & SMALL_MOVE) != 0) {
                    dx = r.i8();
                    dz = r.i8();
                }
                if ((mask & MOVE) != 0) {
                    x = r.i16();
                    z = r.i16();
                }
                Integer aim = (mask & AIM) != 0 ? r.u8() : null;
                Integer health = (mask & HEALTH) != 0 ? r.u8() : null;
                Integer level = (mask & LEVEL) != 0 ? r.u8() : null;
                Integer classId = (mask & CLASS) != 0 ? r.u8() : null;
                Integer flags = (mask & FLAGS) != 0 ? r.u8() : null;
                if ((mask & EXTENSION) != 0) {
                    r.skip(r.count());
                }
                tanks.add(new TankChange(id, dx, dz, x, z, aim, health, level, classId, flags));
            }
            return new TankUpdate(Collections.unmodifiableList(tanks));
        }

        @Override
        public int type() {
            return MessageType.TANK_UPDATE;
        }

        @Override
        public void write(PacketWriter w) {
            begin(w);
            for (TankChange t : tanks) {
                item(w, t.id, t.mask(), orZero(t.dx), orZero(t.dz), orZero(t.x), orZero(t.z), orZero(t.aim), orZero(t.health),
                        orZero(t.level), orZero(t.classId), orZero(t.flags));
            }
            end(w, tanks.size());
        }

        private static int orZero(Integer value) {
            return value == null ? 0 : value;
        }
    }

    /** One tank of a TankUpdate. A null field didn't change. */
    @Value
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class TankChange {
        int id;
        Integer dx;
        Integer dz;
        Integer x;
        Integer z;
        Integer aim;
        Integer health;
        Integer level;
        Integer classId;
        Integer flags;

        /** The bits of the fields that are not null. */
        @JsonProperty("mask")
        public int mask() {
            return (dx != null || dz != null ? TankUpdate.SMALL_MOVE : 0) | (x != null || z != null ? TankUpdate.MOVE : 0)
                    | (aim != null ? TankUpdate.AIM : 0) | (health != null ? TankUpdate.HEALTH : 0)
                    | (level != null ? TankUpdate.LEVEL : 0) | (classId != null ? TankUpdate.CLASS : 0)
                    | (flags != null ? TankUpdate.FLAGS : 0);
        }
    }

    /** Out of view, dead, or left the room. */
    @Value
    public static class TankLeave implements ServerMessage {
        List<Integer> ids;

        public static void begin(PacketWriter w) {
            beginList(w, MessageType.TANK_LEAVE);
        }

        public static void item(PacketWriter w, int id) {
            w.u8(id);
        }

        public static void end(PacketWriter w, int count) {
            Lists.end(w, count);
        }

        @Override
        public int type() {
            return MessageType.TANK_LEAVE;
        }

        @Override
        public void write(PacketWriter w) {
            Lists.writeU8s(w, type(), ids);
        }
    }

    /**
     * The drones of a drone tank (D90): on enter with the positions of the living drones, in bit order; on a change of
     * `alive` or speed without positions. Also for your own tank.
     */
    @Value
    public static class Drones implements ServerMessage {
        int tankId;
        /** Bit i = place i on the ring has a drone. */
        int alive;
        /** speed16 */
        int speed;
        List<DronePlace> places;

        /** A change: no positions. */
        public static void writeChange(PacketWriter w, int tankId, int alive, int speed) {
            w.begin(MessageType.DRONES).u8(tankId).u16(alive).u16(speed).u8(0).end();
        }

        static Drones read(PacketReader r) {
            int tankId = r.u8();
            int alive = r.u16();
            int speed = r.u16();
            int n = r.u8();
            List<DronePlace> places = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                places.add(new DronePlace(r.i8(), r.i8()));
            }
            return new Drones(tankId, alive, speed, Collections.unmodifiableList(places));
        }

        @Override
        public int type() {
            return MessageType.DRONES;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(tankId).u16(alive).u16(speed).u8(places.size());
            places.forEach(p -> w.i8(p.dx).i8(p.dz));
            w.end();
        }
    }

    /** A drone position relative to its tank, in 1/4 u. */
    @Value
    public static class DronePlace {
        int dx;
        int dz;
    }

    /** A tank fired: one bullet per barrel, ids firstBulletId + i in barrel order. */
    @Value
    public static class Volley implements ServerMessage {
        int tankId;
        /** Class and level give barrels, bullet size and range, also for a shooter outside your view. */
        int classId;
        int level;
        int firstBulletId;
        /** pos of the tank's centre */
        int x;
        int z;
        /** ang16 */
        int aim;
        /** speed16 */
        int speed;

        public static void write(PacketWriter w, int tankId, int classId, int level, int firstBulletId, int x, int z, int aim,
                int speed) {
            w.begin(MessageType.VOLLEY).u8(tankId).u8(classId).u8(level).u16(firstBulletId).i16(x).i16(z).u16(aim).u16(speed).end();
        }

        @Override
        public int type() {
            return MessageType.VOLLEY;
        }

        @Override
        public void write(PacketWriter w) {
            write(w, tankId, classId, level, firstBulletId, x, z, aim, speed);
        }
    }

    /** Bullets that ended by a hit. Unknown ids are ignored by the client. */
    @Value
    public static class BulletEnd implements ServerMessage {
        List<Integer> bulletIds;

        public static void begin(PacketWriter w) {
            beginList(w, MessageType.BULLET_END);
        }

        public static void item(PacketWriter w, int bulletId) {
            w.u16(bulletId);
        }

        public static void end(PacketWriter w, int count) {
            Lists.end(w, count);
        }

        @Override
        public int type() {
            return MessageType.BULLET_END;
        }

        @Override
        public void write(PacketWriter w) {
            Lists.writeU16s(w, type(), bulletIds);
        }
    }

    @Value
    public static class ShapeEnter implements ServerMessage {
        List<ShapeEntry> shapes;

        public static void begin(PacketWriter w) {
            beginList(w, MessageType.SHAPE_ENTER);
        }

        public static void item(PacketWriter w, int id, int shapeType, int x, int z, int health) {
            w.u16(id).u8(shapeType).i16(x).i16(z).u8(health);
        }

        public static void end(PacketWriter w, int count) {
            Lists.end(w, count);
        }

        static ShapeEnter read(PacketReader r) {
            int n = r.count();
            List<ShapeEntry> shapes = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                shapes.add(new ShapeEntry(r.u16(), r.u8(), r.i16(), r.i16(), r.u8()));
            }
            return new ShapeEnter(Collections.unmodifiableList(shapes));
        }

        @Override
        public int type() {
            return MessageType.SHAPE_ENTER;
        }

        @Override
        public void write(PacketWriter w) {
            begin(w);
            shapes.forEach(s -> item(w, s.id, s.shapeType, s.x, s.z, s.health));
            end(w, shapes.size());
        }
    }

    @Value
    public static class ShapeEntry {
        int id;
        /** the index in shapes.json: 0 cube, 1 pyramid, 2 icosphere */
        int shapeType;
        int x;
        int z;
        /** frac8 */
        int health;
    }

    @Value
    public static class ShapeHealth implements ServerMessage {
        List<ShapeHealthEntry> shapes;

        public static void begin(PacketWriter w) {
            beginList(w, MessageType.SHAPE_HEALTH);
        }

        public static void item(PacketWriter w, int id, int health) {
            w.u16(id).u8(health);
        }

        public static void end(PacketWriter w, int count) {
            Lists.end(w, count);
        }

        static ShapeHealth read(PacketReader r) {
            int n = r.count();
            List<ShapeHealthEntry> shapes = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                shapes.add(new ShapeHealthEntry(r.u16(), r.u8()));
            }
            return new ShapeHealth(Collections.unmodifiableList(shapes));
        }

        @Override
        public int type() {
            return MessageType.SHAPE_HEALTH;
        }

        @Override
        public void write(PacketWriter w) {
            begin(w);
            shapes.forEach(s -> item(w, s.id, s.health));
            end(w, shapes.size());
        }
    }

    @Value
    public static class ShapeHealthEntry {
        int id;
        /** frac8 */
        int health;
    }

    @Value
    public static class ShapeLeave implements ServerMessage {
        List<ShapeGone> shapes;

        public static void begin(PacketWriter w) {
            beginList(w, MessageType.SHAPE_LEAVE);
        }

        public static void item(PacketWriter w, int id, int destroyedBy) {
            w.u16(id).u8(destroyedBy);
        }

        public static void end(PacketWriter w, int count) {
            Lists.end(w, count);
        }

        static ShapeLeave read(PacketReader r) {
            int n = r.count();
            List<ShapeGone> shapes = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                shapes.add(new ShapeGone(r.u16(), r.u8()));
            }
            return new ShapeLeave(Collections.unmodifiableList(shapes));
        }

        @Override
        public int type() {
            return MessageType.SHAPE_LEAVE;
        }

        @Override
        public void write(PacketWriter w) {
            begin(w);
            shapes.forEach(s -> item(w, s.id, s.destroyedBy));
            end(w, shapes.size());
        }
    }

    @Value
    public static class ShapeGone {
        int id;
        /** 0 = out of view, otherwise the tank that destroyed it */
        int destroyedBy;
    }

    @Value
    public static class GemEnter implements ServerMessage {
        List<GemEntry> gems;

        public static void begin(PacketWriter w) {
            beginList(w, MessageType.GEM_ENTER);
        }

        public static void item(PacketWriter w, int id, int x, int z) {
            w.u8(id).i16(x).i16(z);
        }

        public static void end(PacketWriter w, int count) {
            Lists.end(w, count);
        }

        static GemEnter read(PacketReader r) {
            int n = r.count();
            List<GemEntry> gems = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                gems.add(new GemEntry(r.u8(), r.i16(), r.i16()));
            }
            return new GemEnter(Collections.unmodifiableList(gems));
        }

        @Override
        public int type() {
            return MessageType.GEM_ENTER;
        }

        @Override
        public void write(PacketWriter w) {
            begin(w);
            gems.forEach(g -> item(w, g.id, g.x, g.z));
            end(w, gems.size());
        }
    }

    @Value
    public static class GemEntry {
        int id;
        int x;
        int z;
    }

    @Value
    public static class GemLeave implements ServerMessage {
        List<GemGone> gems;

        public static void begin(PacketWriter w) {
            beginList(w, MessageType.GEM_LEAVE);
        }

        public static void item(PacketWriter w, int id, int takenBy) {
            w.u8(id).u8(takenBy);
        }

        public static void end(PacketWriter w, int count) {
            Lists.end(w, count);
        }

        static GemLeave read(PacketReader r) {
            int n = r.count();
            List<GemGone> gems = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                gems.add(new GemGone(r.u8(), r.u8()));
            }
            return new GemLeave(Collections.unmodifiableList(gems));
        }

        @Override
        public int type() {
            return MessageType.GEM_LEAVE;
        }

        @Override
        public void write(PacketWriter w) {
            begin(w);
            gems.forEach(g -> item(w, g.id, g.takenBy));
            end(w, gems.size());
        }
    }

    @Value
    public static class GemGone {
        int id;
        /** 0 = out of view, otherwise the tank that took it */
        int takenBy;
    }

    /** Mines that come into view: only own ones, a teammate's, and an enemy's near a Detection Scope (economy-and-shop.md §4.1). */
    @Value
    public static class MineEnter implements ServerMessage {
        List<MineEntry> mines;

        public static void begin(PacketWriter w) {
            beginList(w, MessageType.MINE_ENTER);
        }

        public static void item(PacketWriter w, int id, int ownerTankId, int x, int z, int armIn) {
            w.u16(id).u8(ownerTankId).i16(x).i16(z).u8(armIn);
        }

        public static void end(PacketWriter w, int count) {
            Lists.end(w, count);
        }

        static MineEnter read(PacketReader r) {
            int n = r.count();
            List<MineEntry> mines = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                mines.add(new MineEntry(r.u16(), r.u8(), r.i16(), r.i16(), r.u8()));
            }
            return new MineEnter(Collections.unmodifiableList(mines));
        }

        @Override
        public int type() {
            return MessageType.MINE_ENTER;
        }

        @Override
        public void write(PacketWriter w) {
            begin(w);
            mines.forEach(m -> item(w, m.id, m.ownerTankId, m.x, m.z, m.armIn));
            end(w, mines.size());
        }
    }

    @Value
    public static class MineEntry {
        int id;
        int ownerTankId;
        int x;
        int z;
        /** Ticks until it is armed; 0 = armed. */
        int armIn;
    }

    /** Mines that left the view: out of view, ran out, exploded, or no longer seen. */
    @Value
    public static class MineLeave implements ServerMessage {
        List<Integer> ids;

        public static void begin(PacketWriter w) {
            beginList(w, MessageType.MINE_LEAVE);
        }

        public static void item(PacketWriter w, int id) {
            w.u16(id);
        }

        public static void end(PacketWriter w, int count) {
            Lists.end(w, count);
        }

        static MineLeave read(PacketReader r) {
            int n = r.count();
            List<Integer> ids = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                ids.add(r.u16());
            }
            return new MineLeave(Collections.unmodifiableList(ids));
        }

        @Override
        public int type() {
            return MessageType.MINE_LEAVE;
        }

        @Override
        public void write(PacketWriter w) {
            begin(w);
            ids.forEach(id -> item(w, id));
            end(w, ids.size());
        }
    }

    /** A mine exploded at this place: to everybody who has the place in view, also when the mine itself was hidden. */
    @Value
    public static class MineBlast implements ServerMessage {
        int ownerTankId;
        int x;
        int z;

        static MineBlast read(PacketReader r) {
            return new MineBlast(r.u8(), r.i16(), r.i16());
        }

        public static void write(PacketWriter w, int ownerTankId, int x, int z) {
            w.begin(MessageType.MINE_BLAST).u8(ownerTankId).i16(x).i16(z).end();
        }

        @Override
        public int type() {
            return MessageType.MINE_BLAST;
        }

        @Override
        public void write(PacketWriter w) {
            write(w, ownerTankId, x, z);
        }
    }
}
