package io.tanio.game.protocol;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.Value;

/** Server messages about your own tank (game-protocol.md §5.2). Your tank is never in TankEnter, TankUpdate or TankLeave. */
public final class SelfMessages {

    private SelfMessages() {
    }

    /** Every tick while alive: the state after the input Tick.ackSeq, for the prediction (§8). */
    @Value
    public static class SelfMotion implements ServerMessage {
        float x;
        float z;
        float vx;
        float vz;
        /** ms collected toward the next volley or drone, rounded down; it stops at the reload time. */
        int fireClock;

        public static void write(PacketWriter w, double x, double z, double vx, double vz, int fireClock) {
            w.begin(MessageType.SELF_MOTION).f32(x).f32(z).f32(vx).f32(vz).u16(fireClock).end();
        }

        @Override
        public int type() {
            return MessageType.SELF_MOTION;
        }

        @Override
        public void write(PacketWriter w) {
            write(w, x, z, vx, vz, fireClock);
        }
    }

    /**
     * What changed of your tank (game-protocol.md §6.2). A field that is null wasn't sent; the mask has a bit for each
     * group that is there. Bits 8–15 belong to later versions: an old client reads its own fields and skips the rest.
     */
    @Value
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class SelfState implements ServerMessage {
        public static final int HEALTH = 1;
        public static final int EXP = 1 << 1;
        public static final int SKILL_POINTS = 1 << 2;
        public static final int CLASS = 1 << 3;
        public static final int BUFF = 1 << 4;
        public static final int CLASS_CHOICE = 1 << 5;
        public static final int STATS = 1 << 6;
        public static final int FLAGS = 1 << 7;
        public static final int ITEMS = 1 << 8;
        public static final int FLAG_PROTECTED = 1;
        public static final int FLAG_IDLE = 2;

        /** bit 0 */
        Health health;
        /** bit 1 */
        Exp exp;
        /** bit 2 */
        SkillPoints skillPoints;
        /** bit 3 */
        Integer classId;
        /** bit 4 */
        BuffState buff;
        /** bit 5: children of your class that you may choose now */
        List<Integer> classChoice;
        /** bit 6 */
        FinalStats stats;
        /** bit 7: FLAG_PROTECTED, FLAG_IDLE */
        Integer flags;
        /** bit 8: the equipment of the ticket, in item order */
        List<ItemState> items;

        /** The bits of the fields that are not null. */
        @JsonProperty("mask")
        public int mask() {
            return (health != null ? HEALTH : 0) | (exp != null ? EXP : 0) | (skillPoints != null ? SKILL_POINTS : 0)
                    | (classId != null ? CLASS : 0) | (buff != null ? BUFF : 0) | (classChoice != null ? CLASS_CHOICE : 0)
                    | (stats != null ? STATS : 0) | (flags != null ? FLAGS : 0) | (items != null ? ITEMS : 0);
        }

        static SelfState read(PacketReader r) {
            int mask = r.u16();
            Health health = (mask & HEALTH) != 0 ? new Health(r.u16(), r.u16()) : null;
            Exp exp = (mask & EXP) != 0 ? new Exp(r.vu(), r.u8()) : null;
            SkillPoints points = null;
            if ((mask & SKILL_POINTS) != 0) {
                int unspent = r.u8();
                points = new SkillPoints(unspent, readU8s(r, 8));
            }
            Integer classId = (mask & CLASS) != 0 ? r.u8() : null;
            BuffState buff = (mask & BUFF) != 0 ? new BuffState(r.u8(), r.u8()) : null;
            List<Integer> choice = (mask & CLASS_CHOICE) != 0 ? readU8s(r, r.u8()) : null;
            FinalStats stats = null;
            if ((mask & STATS) != 0) {
                List<Float> values = new ArrayList<>(8);
                for (int i = 0; i < 8; i++) {
                    values.add(r.f32());
                }
                stats = new FinalStats(Collections.unmodifiableList(values), r.f32(), r.f32());
            }
            Integer flags = (mask & FLAGS) != 0 ? r.u8() : null;
            List<ItemState> items = null;
            if ((mask & ITEMS) != 0) {
                int n = r.u8();
                items = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    items.add(new ItemState(r.u8(), r.u8(), r.u8(), r.u16(), r.u16()));
                }
                items = Collections.unmodifiableList(items);
            }
            return new SelfState(health, exp, points, classId, buff, choice, stats, flags, items);
        }

        private static List<Integer> readU8s(PacketReader r, int n) {
            List<Integer> result = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                result.add(r.u8());
            }
            return Collections.unmodifiableList(result);
        }

        @Override
        public int type() {
            return MessageType.SELF_STATE;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u16(mask());
            if (health != null) {
                w.u16(health.health).u16(health.maxHealth);
            }
            if (exp != null) {
                w.vu(exp.exp).u8(exp.level);
            }
            if (skillPoints != null) {
                checkSize(skillPoints.points, 8, "skillPoints.points");
                w.u8(skillPoints.unspent);
                skillPoints.points.forEach(w::u8);
            }
            if (classId != null) {
                w.u8(classId);
            }
            if (buff != null) {
                w.u8(buff.buffId).u8(buff.canChoose);
            }
            if (classChoice != null) {
                w.u8(classChoice.size());
                classChoice.forEach(w::u8);
            }
            if (stats != null) {
                checkSize(stats.values, 8, "stats.values");
                stats.values.forEach(w::f32);
                w.f32(stats.speedLimit).f32(stats.scale);
            }
            if (flags != null) {
                w.u8(flags);
            }
            if (items != null) {
                w.u8(items.size());
                items.forEach(i -> writeItem(w, i.item, i.left, i.flags, i.readyIn, i.activeFor));
            }
            w.end();
        }

        /** One item of bit 8; the times are in ticks from the tick of the packet, at most 65,535. */
        public static void writeItem(PacketWriter w, int item, int left, int flags, long readyIn, long activeFor) {
            w.u8(item).u8(left).u8(flags).u16(ticks(readyIn)).u16(ticks(activeFor));
        }

        private static int ticks(long ticks) {
            return (int) Math.min(0xFFFF, Math.max(0, ticks));
        }

        private static void checkSize(List<?> values, int size, String name) {
            if (values.size() != size) {
                throw new IllegalArgumentException(name + " needs " + size + " numbers");
            }
        }
    }

    @Value
    public static class Health {
        /** rounded up */
        int health;
        int maxHealth;
    }

    @Value
    public static class Exp {
        /** battle exp, whole */
        long exp;
        int level;
    }

    @Value
    public static class SkillPoints {
        int unspent;
        /** points per stat, in the order of Stat */
        List<Integer> points;
    }

    @Value
    public static class BuffState {
        /** 255 = none */
        int buffId;
        /** 0 or 1 */
        int canChoose;
    }

    /** One piece of equipment of the tank (economy-and-shop.md §4.1). */
    @Value
    public static class ItemState {
        public static final int FLAG_BLOCKED = 1;

        /** Codes.ITEM_* */
        int item;
        /** uses left in this visit */
        int left;
        /** FLAG_BLOCKED: can't be used now for another reason than the cooldown (Level Up in this life or at the level cap, 2 mines out) */
        int flags;
        /** ticks until it can be used again; 0 = now */
        int readyIn;
        /** ticks until its effect ends; 0 = no effect */
        int activeFor;
    }

    /** The final stats: class, points, level, persistent bonus and buff together. */
    @Value
    public static class FinalStats {
        /** In the order of Stat. */
        List<Float> values;
        float speedLimit;
        float scale;
    }

    /** Your tank is alive: after Respawn, and in the Welcome packet if it's alive. */
    @Value
    public static class LifeStart implements ServerMessage {
        int startLevel;

        @Override
        public int type() {
            return MessageType.LIFE_START;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(startLevel).end();
        }
    }

    /** Your life ended. The numbers are those of the result. */
    @Value
    public static class LifeEnd implements ServerMessage {
        /** EndReason code */
        int reason;
        int killerKind;
        int killerTankId;
        long score;
        long earned;
        int kills;
        int botKills;
        int shapes;
        int gems;
        long activeSeconds;
        int maxLevel;
        int respawnLevel;
        /** seconds left before Respawn starts the next life (Guild War: up to 5, D174); an earlier Respawn waits. 0: at once */
        int respawnSeconds;

        static LifeEnd read(PacketReader r) {
            return new LifeEnd(r.u8(), r.u8(), r.u8(), r.vu(), r.vu(), r.u16(), r.u16(), r.u16(), r.u16(), r.u32(), r.u8(), r.u8(),
                    r.u8());
        }

        @Override
        public int type() {
            return MessageType.LIFE_END;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(reason).u8(killerKind).u8(killerTankId).vu(score).vu(earned).u16(kills).u16(botKills).u16(shapes)
                    .u16(gems).u32(activeSeconds).u8(maxLevel).u8(respawnLevel).u8(respawnSeconds).end();
        }
    }

    /** Your tank fired in the step of input `seq`; like Volley. */
    @Value
    public static class SelfVolley implements ServerMessage {
        int seq;
        int firstBulletId;
        int x;
        int z;
        int aim;
        int speed;

        public static void write(PacketWriter w, int seq, int firstBulletId, int x, int z, int aim, int speed) {
            w.begin(MessageType.SELF_VOLLEY).u16(seq).u16(firstBulletId).i16(x).i16(z).u16(aim).u16(speed).end();
        }

        @Override
        public int type() {
            return MessageType.SELF_VOLLEY;
        }

        @Override
        public void write(PacketWriter w) {
            write(w, seq, firstBulletId, x, z, aim, speed);
        }
    }
}
