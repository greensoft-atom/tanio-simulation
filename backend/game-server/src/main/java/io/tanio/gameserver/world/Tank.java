package io.tanio.gameserver.world;

import io.tanio.game.data.Stat;
import io.tanio.game.data.TankClass;
import io.tanio.game.protocol.Protocol;
import java.time.Instant;

/**
 * A tank in a room, from join to leave; it lives many lives. Plain data with public fields: the systems of {@code sim} change
 * it, and only the worker thread of its room touches it (realtime-and-rooms.md §5.2). Times are tick numbers, distances units.
 */
public final class Tank {

    public static final int NO_BUFF = Protocol.NO_BUFF;

    /** The protocol id, 1–255. */
    public final int id;
    public final Profile profile;
    /** The inputs of a player; bots set the input of the tick directly. */
    public final InputBuffer inputs = new InputBuffer();
    public final DroneSwarm drones = new DroneSwarm();
    /** Codes.TEAM_*: 0 in modes without teams. Fixed from the join to the leave (a takeover keeps it). */
    public int team;

    // ---------------------------------------------------------------- the life

    /** 0 before the first life, then 1, 2, … A bullet remembers the life that fired it. */
    public int life;
    /** Entity serial of this life, for the touching pairs. */
    public int serial;
    public boolean alive;
    public Instant startedAt;
    public long startTick;
    public int startLevel;
    public double startExp;
    /** When the life ended (the view stays at the place of death) and the level then (the next life's level). */
    public long deathTick;
    public int deathLevel;

    // ---------------------------------------------------------------- place and motion

    public double x;
    public double z;
    public double vx;
    public double vz;
    /** The place at the start of this tick, for swept collisions. */
    public double prevX;
    public double prevZ;

    // ---------------------------------------------------------------- the input of this tick

    /** (moveX, moveZ) / 127 = direction × strength. */
    public int moveX;
    public int moveZ;
    /** ang16 */
    public int aim;
    public boolean firing;

    // ---------------------------------------------------------------- class, level, stats

    public TankClass tankClass;
    public int level;
    public double exp;
    public final int[] points = new int[Stat.values().length];
    public int unspent;
    /** The buff index, or {@link #NO_BUFF}. */
    public int buff = NO_BUFF;
    /** The final stats: class, points, level, persistent bonus and buff (tank-classes.md §8, rule 2). */
    public final double[] stats = new double[Stat.values().length];
    /** Penetration without the persistent bonus (D76). */
    public double penetrationFight;
    /** (Move without buff + recoil) × 0.5 (D88). */
    public double speedLimit;
    public double scale;
    public double radius;
    /** Raised whenever the stats are computed again, so the owner gets them in SelfState. */
    public int statsVersion;
    public double health;
    public double maxHealth;
    /** Seconds collected toward the next volley; it stops at the reload time while the tank doesn't fire (D87). */
    public double fireClock;

    // ---------------------------------------------------------------- protection, damage, activity

    /** A player is connected; a tank whose connection was lost stands still for 30 s, and its time isn't active. */
    public boolean connected;
    public boolean protectedNow;
    public long protectionEndTick;
    public long lastDamageTick = Long.MIN_VALUE / 2;
    /** Damage by another tank: Leave in a fight waits 10 s after it (realtime-and-rooms.md §4). */
    public long lastTankDamageTick = Long.MIN_VALUE / 2;
    /** The last tick when move, aim or fire changed (game-protocol.md §8.1, rule 7). */
    public long lastActivityTick;
    public boolean idle;

    // ---------------------------------------------------------------- counters of the life (the result)

    public int maxLevel;
    public int kills;
    public int botKills;
    public int shapes;
    public int gems;
    public long activeTicks;

    public Tank(int id, Profile profile) {
        this.id = id;
        this.profile = profile;
    }

    public double stat(Stat stat) {
        return stats[stat.ordinal()];
    }

    public boolean isBot() {
        return profile.isBot();
    }

    public long accountId() {
        return profile.getAccountId();
    }

    /** The seconds between two volleys (or two new drones). */
    public double reloadPeriod() {
        return 1 / stat(Stat.RELOAD);
    }

    @Override
    public String toString() {
        return "tank " + id + " (" + profile.getNickname() + ")";
    }
}
