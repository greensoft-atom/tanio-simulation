package io.tanio.gameserver.sim;

import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.Values;
import io.tanio.gameserver.world.Bullets;
import io.tanio.gameserver.world.DroneSwarm;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import io.tanio.gameserver.world.WorldEvents;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The bases of a team mode (game-modes.md §6, D142); nothing in modes without teams.
 *
 * <p>{@link #shots} runs before the contacts: a bullet or drone whose move of this tick crosses the border of any base ends there,
 * in both directions, so nobody hits into or out of a base. A new bullet also ends if the way from the centre of its tank to the
 * muzzle crosses a border, and a drone whenever the line from its tank to it crosses one: so a muzzle or a drone ring that reaches
 * over the border doesn't get around the rule, and a drone tank that walks into a base leaves its drones behind (D151). Such a
 * bullet is in BulletEnd, like a hit; such a drone comes back after a reload, like a used-up one.
 *
 * <p>{@link #tanks} runs after the damage and the regeneration: an enemy tank inside a base loses a share of its max health per
 * second, and its death has no killer (killerKind 3, no kill credit); a tank inside its own base heals. A protected tank takes no
 * damage, as everywhere.
 */
public final class BaseSystem {

    private final World world;
    private final DamageSystem damage;
    private final List<ModeRules.Base> bases;
    private final double damagePerTick;
    private final double healPerTick;
    /** Per tank id: where its volley of this tick started (the centre of the tank before it moved), and in which tick. */
    private final double[] fireX;
    private final double[] fireZ;
    private final long[] fireTick;

    public BaseSystem(World world, DamageSystem damage) {
        this.world = world;
        this.damage = damage;
        ModeRules.Teams teams = world.rules.getTeams();
        this.bases = teams == null ? Collections.emptyList() : teams.safeBases(); // none in Tag: only where its teams spawn
        this.damagePerTick = teams == null ? 0 : teams.getBaseDamagePerSecond() * World.TICK;
        this.healPerTick = teams == null ? 0 : teams.getBaseHealPerSecond() * World.TICK;
        this.fireX = new double[world.tanks.length];
        this.fireZ = new double[world.tanks.length];
        this.fireTick = new long[world.tanks.length];
        Arrays.fill(fireTick, -1);
    }

    public void shots() {
        if (bases.isEmpty()) {
            return;
        }
        WorldEvents events = world.events;
        for (int v = 0; v < events.volleyTank.size(); v++) {
            int tank = events.volleyTank.get(v);
            fireX[tank] = Values.posToUnits(events.volleyX.get(v));
            fireZ[tank] = Values.posToUnits(events.volleyZ.get(v));
            fireTick[tank] = world.tick;
        }
        Bullets b = world.bullets;
        for (int slot = 0; slot < b.size(); slot++) {
            if (b.ended[slot]) {
                continue;
            }
            int owner = b.ownerId[slot];
            boolean fired = b.startTick[slot] == world.tick && fireTick[owner] == world.tick;
            if (crossesABorder(b.prevX[slot], b.prevZ[slot], b.x[slot], b.z[slot])
                    || fired && crossesABorder(fireX[owner], fireZ[owner], b.startX[slot], b.startZ[slot])) {
                b.ended[slot] = true;
                events.bulletEndId.add(b.id[slot]);
                events.bulletEndX.add((int) Math.round(b.x[slot]));
                events.bulletEndZ.add((int) Math.round(b.z[slot]));
                events.bulletEndRange.add((int) Math.ceil(b.range[slot]));
            }
        }
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            DroneSwarm d = tank.drones;
            if (!tank.alive || d.aliveMask == 0) {
                continue;
            }
            for (int place = 0; place < d.places; place++) {
                if (d.isAlive(place) && (crossesABorder(d.prevX[place], d.prevZ[place], d.x[place], d.z[place])
                        || crossesABorder(tank.x, tank.z, d.x[place], d.z[place]))) {
                    d.aliveMask &= ~(1 << place);
                    d.awayMask |= 1 << place;
                    d.comeBackIn[place] = tank.reloadPeriod();
                }
            }
        }
    }

    public void tanks() {
        if (bases.isEmpty()) {
            return;
        }
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (!tank.alive) {
                continue;
            }
            ModeRules.Base base = baseAt(tank.x, tank.z);
            if (base == null) {
                continue;
            }
            if (base.getTeam() == tank.team) {
                tank.health = Math.min(tank.maxHealth, tank.health + tank.maxHealth * healPerTick);
            } else if (!tank.protectedNow && !world.peaceful) {
                damage.damage(tank, tank.maxHealth * damagePerTick, false);
                if (tank.health <= 0) {
                    damage.kill(tank, Codes.KILLER_BASE, null, false);
                }
            }
        }
    }

    /** The base at this point, or null. */
    public ModeRules.Base baseAt(double x, double z) {
        for (int i = 0; i < bases.size(); i++) {
            if (bases.get(i).contains(x, z)) {
                return bases.get(i);
            }
        }
        return null;
    }

    private boolean crossesABorder(double x0, double z0, double x1, double z1) {
        for (int i = 0; i < bases.size(); i++) {
            if (crosses(bases.get(i), x0, z0, x1, z1)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the move from (x0, z0) to (x1, z1) goes in or out of the base, or through one of its corners. */
    static boolean crosses(ModeRules.Base base, double x0, double z0, double x1, double z1) {
        boolean in0 = base.contains(x0, z0);
        boolean in1 = base.contains(x1, z1);
        if (in0 != in1) {
            return true;
        }
        return !in0 && touches(base, x0, z0, x1, z1);
    }

    /** Whether a segment with both ends outside the rectangle passes through it (the slab test). */
    private static boolean touches(ModeRules.Base base, double x0, double z0, double x1, double z1) {
        double t0 = 0;
        double t1 = 1;
        double dx = x1 - x0;
        double dz = z1 - z0;
        double[] p = {-dx, dx, -dz, dz};
        double[] q = {x0 - base.getMinX(), base.getMaxX() - x0, z0 - base.getMinZ(), base.getMaxZ() - z0};
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0) {
                if (q[i] < 0) {
                    return false;
                }
            } else {
                double t = q[i] / p[i];
                if (p[i] < 0) {
                    t0 = Math.max(t0, t);
                } else {
                    t1 = Math.min(t1, t);
                }
            }
        }
        return t0 <= t1;
    }
}
