package io.tanio.gameserver.mode;

import io.tanio.game.data.ModeRules;
import io.tanio.game.data.Stat;
import io.tanio.game.data.TankClass;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.Values;
import io.tanio.gameserver.world.Profile;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The dominators of a mode (game-modes.md §8: Domination; §12: the centre of Guild Clash), from the domination part of its file. A
 * dominator is a tank of the room with the bot flag that stands still: it aims at the nearest enemy in range and fires, a neutral
 * one doesn't. It can't die: at 0 health it goes to the team that dealt it the most damage in the last seconds and comes back with
 * full health. What holding them means is the mode's.
 */
final class Dominators {

    private final World world;
    private final ModeRules.Domination rules;
    private final int teams;
    private final int window;
    private final Dominator[] dominators;

    /** One dominator: its tank, and the damage per team in each of the last seconds (a ring of `window` seconds). */
    private static final class Dominator {
        final ModeRules.Dominator place;
        Tank tank;
        final long[] second;
        final double[][] damage;

        Dominator(ModeRules.Dominator place, int window, int teams) {
            this.place = place;
            this.second = new long[window];
            this.damage = new double[window][teams + 1];
            Arrays.fill(second, -1);
        }

        void clearDamage() {
            Arrays.fill(second, -1);
            for (double[] d : damage) {
                Arrays.fill(d, 0);
            }
        }
    }

    Dominators(World world) {
        this.world = world;
        this.rules = world.rules.getDomination();
        this.teams = world.rules.getTeams().count();
        this.window = rules.getCaptureWindowSeconds();
        this.dominators = new Dominator[rules.getDominators().size()];
        for (int i = 0; i < dominators.length; i++) {
            dominators[i] = new Dominator(rules.getDominators().get(i), window, teams);
        }
    }

    int count() {
        return dominators.length;
    }

    /** The dominators: tanks with the bot flag, the class and level of the mode file, the health factor as a bonus; neutral. */
    List<ModeTank> newTanks() {
        double[] bonus = new double[Stat.values().length];
        bonus[Stat.MAX_HEALTH.ordinal()] = (rules.getHealthFactor() - 1) * 100;
        TankClass tankClass = world.data.getClasses().find(rules.getTankClass()).orElseThrow(IllegalStateException::new);
        List<ModeTank> list = new ArrayList<>(dominators.length);
        for (Dominator d : dominators) {
            Profile profile = new Profile(0, true, "Dominator " + d.place.getName(), 0, 0, "", "", "", 0, bonus);
            Tank tank = new Tank(world.freeTankId(), profile);
            tank.dominator = true;
            tank.team = Codes.TEAM_NONE;
            tank.connected = true;
            world.addTank(tank);
            d.tank = tank;
            list.add(new ModeTank(tank, tankClass, rules.getLevel(), d.place.getX(), d.place.getZ()));
        }
        return list;
    }

    void tankHit(Tank victim, Tank attacker, double amount) {
        if (!victim.dominator || attacker == null || attacker.team <= 0 || attacker.team > teams) {
            return;
        }
        Dominator d = of(victim);
        if (d == null) {
            return;
        }
        long second = world.tick / Protocol.TICK_RATE;
        int slot = (int) (second % window);
        if (d.second[slot] != second) {
            d.second[slot] = second;
            Arrays.fill(d.damage[slot], 0);
        }
        d.damage[slot][attacker.team] += amount;
    }

    /** At 0 health a dominator goes to the team that dealt it the most damage in the window, with full health. */
    boolean keepsAlive(Tank victim, Tank killer) {
        if (!victim.dominator) {
            return false;
        }
        Dominator d = of(victim);
        int team = d == null ? 0 : mostDamage(d);
        if (team == 0 && killer != null && killer.team > 0 && killer.team <= teams) {
            team = killer.team;
        }
        if (team > 0) {
            victim.team = team;
        }
        victim.health = victim.maxHealth;
        victim.firing = false;
        if (d != null) {
            d.clearDamage();
        }
        return true;
    }

    /** Every tick, also outside a match: each stays at its place, aims and fires. */
    void step() {
        for (Dominator d : dominators) {
            Tank tank = d.tank;
            if (tank == null) {
                continue;
            }
            place(tank, d.place.getX(), d.place.getZ());
            aim(tank);
        }
    }

    /** A new match: all neutral again, with full health. */
    void reset() {
        for (Dominator d : dominators) {
            if (d.tank != null) {
                d.tank.team = Codes.TEAM_NONE;
                d.tank.health = d.tank.maxHealth;
                d.tank.firing = false;
            }
            d.clearDamage();
        }
    }

    /** The dominators of the team are neutral again, with full health (its side gave up, Guild Clash). */
    void release(int team) {
        for (Dominator d : dominators) {
            if (d.tank != null && d.tank.team == team) {
                d.tank.team = Codes.TEAM_NONE;
                d.tank.health = d.tank.maxHealth;
                d.tank.firing = false;
                d.clearDamage();
            }
        }
    }

    /** Per team id (index 0 unused): the dominators it holds. */
    int[] held() {
        int[] held = new int[teams + 1];
        for (Dominator d : dominators) {
            if (d.tank != null && d.tank.team > 0 && d.tank.team <= teams) {
                held[d.tank.team]++;
            }
        }
        return held;
    }

    /** For ModeState: each dominator and who holds it. */
    List<RoomMessages.DominatorState> states() {
        List<RoomMessages.DominatorState> list = new ArrayList<>(dominators.length);
        for (Dominator d : dominators) {
            if (d.tank != null) {
                list.add(new RoomMessages.DominatorState(d.tank.id, d.tank.team));
            }
        }
        return Collections.unmodifiableList(list);
    }

    private int mostDamage(Dominator d) {
        long now = world.tick / Protocol.TICK_RATE;
        double[] sum = new double[teams + 1];
        for (int slot = 0; slot < window; slot++) {
            if (d.second[slot] >= 0 && now - d.second[slot] < window) {
                for (int team = 1; team <= teams; team++) {
                    sum[team] += d.damage[slot][team];
                }
            }
        }
        int best = 0;
        for (int team = 1; team <= teams; team++) {
            if (sum[team] > 0 && (best == 0 || sum[team] > sum[best])) {
                best = team;
            }
        }
        return best;
    }

    /** The nearest enemy tank in range that it can see (not camouflaged); a neutral dominator doesn't shoot. */
    private void aim(Tank tank) {
        tank.firing = false;
        if (tank.team == Codes.TEAM_NONE) {
            return;
        }
        Tank target = null;
        double best = rules.getRange() * rules.getRange();
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank other = world.tanks[world.tankIds.get(i)];
            if (!other.alive || other.dominator || other.team == tank.team || other.camouflaged) {
                continue;
            }
            double dx = other.x - tank.x;
            double dz = other.z - tank.z;
            double d2 = dx * dx + dz * dz;
            if (d2 <= best) {
                best = d2;
                target = other;
            }
        }
        if (target != null) {
            tank.aim = Values.ang16(Math.atan2(target.x - tank.x, target.z - tank.z));
            tank.firing = true;
        }
    }

    private Dominator of(Tank tank) {
        for (Dominator d : dominators) {
            if (d.tank == tank) {
                return d;
            }
        }
        return null;
    }

    private static void place(Tank tank, double x, double z) {
        tank.x = x;
        tank.z = z;
        tank.prevX = x;
        tank.prevZ = z;
        tank.vx = 0;
        tank.vz = 0;
    }
}
