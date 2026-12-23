package io.tanio.gameserver.mode;

import io.tanio.game.data.Mode;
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
 * Domination (game-modes.md §8, D163, D171): two teams, and dominators that stand still between the bases. A dominator is a tank of
 * the room with the bot flag: it aims at the nearest enemy in range and fires, a neutral one doesn't. It can't die: at 0 health it
 * goes to the team that dealt it the most damage in the last seconds and comes back with full health. A team that holds all of them
 * long enough wins; at the time limit the team that holds more, then the one that held them longer.
 */
public final class DominationMode implements GameMode, MatchGoal {

    private final World world;
    private final ModeRules.Domination rules;
    private final int teams;
    private final int window;
    private final long holdAllTicks;
    private final Dominator[] dominators;
    /** per team id: dominator-ticks of the running match (one dominator held for one tick = 1) */
    private final long[] heldTicks;
    private boolean running;
    private int holdAllTeam;
    private long holdAllSince;
    private int winnerNow;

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

    public DominationMode(World world) {
        this.world = world;
        this.rules = world.rules.getDomination();
        this.teams = world.rules.getTeams().count();
        this.window = rules.getCaptureWindowSeconds();
        this.holdAllTicks = (long) rules.getHoldAllSeconds() * Protocol.TICK_RATE;
        this.dominators = new Dominator[rules.getDominators().size()];
        for (int i = 0; i < dominators.length; i++) {
            dominators[i] = new Dominator(rules.getDominators().get(i), window, teams);
        }
        this.heldTicks = new long[teams + 1];
    }

    @Override
    public Mode mode() {
        return Mode.DOMINATION;
    }

    /** As in 2 Teams; a neutral dominator (team 0) is an enemy of both teams. A tank that left the room hurts everybody but itself. */
    @Override
    public boolean enemies(int tankA, int tankB) {
        if (tankA == tankB) {
            return false;
        }
        Tank a = world.tank(tankA);
        Tank b = world.tank(tankB);
        return a == null || b == null || a.team != b.team;
    }

    /** The dominators: tanks with the bot flag, the class and level of the mode file, the health factor as a bonus; neutral. */
    @Override
    public List<ModeTank> newTanks() {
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

    @Override
    public void tankHit(Tank victim, Tank attacker, double amount) {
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
    @Override
    public boolean keepsAlive(Tank victim, Tank killer) {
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

    /** Step 11: aim and fire, count who holds what, and the goal. */
    @Override
    public void step(World world) {
        for (Dominator d : dominators) {
            Tank tank = d.tank;
            if (tank == null) {
                continue;
            }
            place(tank, d.place.getX(), d.place.getZ());
            aim(tank);
        }
        if (!running) {
            return;
        }
        int[] held = held();
        for (int team = 1; team <= teams; team++) {
            heldTicks[team] += held[team];
        }
        int all = 0;
        for (int team = 1; team <= teams; team++) {
            if (held[team] == dominators.length) {
                all = team;
            }
        }
        if (all != holdAllTeam) {
            holdAllTeam = all;
            holdAllSince = world.tick;
        }
        if (holdAllTeam > 0 && world.tick - holdAllSince >= holdAllTicks) {
            winnerNow = holdAllTeam;
        }
    }

    // ---------------------------------------------------------------- MatchGoal

    @Override
    public void matchStarted() {
        Arrays.fill(heldTicks, 0);
        holdAllTeam = 0;
        holdAllSince = world.tick;
        winnerNow = 0;
        for (Dominator d : dominators) {
            if (d.tank != null) {
                d.tank.team = Codes.TEAM_NONE;
                d.tank.health = d.tank.maxHealth;
                d.tank.firing = false;
            }
            d.clearDamage();
        }
    }

    @Override
    public void setRunning(boolean running) {
        this.running = running;
    }

    @Override
    public int winnerNow() {
        return winnerNow;
    }

    /** The team that holds more; then the one that held them longer; else a draw. */
    @Override
    public int winnerAtTime() {
        int[] held = held();
        int best = 1;
        boolean tie = false;
        for (int team = 2; team <= teams; team++) {
            int order = held[team] != held[best] ? Integer.compare(held[team], held[best]) : Long.compare(heldTicks[team], heldTicks[best]);
            if (order > 0) {
                best = team;
                tie = false;
            } else if (order == 0) {
                tie = true;
            }
        }
        return tie ? 0 : best;
    }

    @Override
    public int score(int team) {
        return team >= 1 && team <= teams ? held()[team] : 0;
    }

    @Override
    public List<RoomMessages.DominatorState> dominators() {
        List<RoomMessages.DominatorState> list = new ArrayList<>(dominators.length);
        for (Dominator d : dominators) {
            if (d.tank != null) {
                list.add(new RoomMessages.DominatorState(d.tank.id, d.tank.team));
            }
        }
        return Collections.unmodifiableList(list);
    }

    // ----------------------------------------------------------------

    private int[] held() {
        int[] held = new int[teams + 1];
        for (Dominator d : dominators) {
            if (d.tank != null && d.tank.team > 0 && d.tank.team <= teams) {
                held[d.tank.team]++;
            }
        }
        return held;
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
