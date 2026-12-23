package io.tanio.gameserver.mode;

import io.tanio.game.data.Mode;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.Arrays;
import java.util.List;

/**
 * Domination (game-modes.md §8, D163, D171): two teams, and dominators that stand still between the bases ({@link Dominators}: they
 * fire at enemies, and at 0 health go to the team that dealt them the most damage). A team that holds all of them long enough
 * wins; at the time limit the team that holds more, then the one that held them longer. Also the DOMINATION rule set of Guild War
 * (§9, D183), with the dominators of its file and without overtime.
 */
public final class DominationMode implements GameMode, MatchGoal {

    private final World world;
    private final Mode mode;
    private final int teams;
    private final long holdAllTicks;
    private final Dominators dominators;
    /** per team id: dominator-ticks of the running match (one dominator held for one tick = 1) */
    private final long[] heldTicks;
    private boolean running;
    private int holdAllTeam;
    private long holdAllSince;
    private int winnerNow;

    public DominationMode(World world) {
        this(world, Mode.DOMINATION);
    }

    /** @param mode DOMINATION, or GUILD_WAR for its DOMINATION rule set */
    public DominationMode(World world, Mode mode) {
        this.world = world;
        this.mode = mode;
        this.teams = world.rules.getTeams().count();
        this.holdAllTicks = (long) world.rules.getDomination().getHoldAllSeconds() * Protocol.TICK_RATE;
        this.dominators = new Dominators(world);
        this.heldTicks = new long[teams + 1];
    }

    @Override
    public Mode mode() {
        return mode;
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

    @Override
    public List<ModeTank> newTanks() {
        return dominators.newTanks();
    }

    @Override
    public void tankHit(Tank victim, Tank attacker, double amount) {
        dominators.tankHit(victim, attacker, amount);
    }

    @Override
    public boolean keepsAlive(Tank victim, Tank killer) {
        return dominators.keepsAlive(victim, killer);
    }

    /** Step 11: aim and fire, count who holds what, and the goal. */
    @Override
    public void step(World world) {
        dominators.step();
        if (!running) {
            return;
        }
        int[] held = dominators.held();
        for (int team = 1; team <= teams; team++) {
            heldTicks[team] += held[team];
        }
        int all = 0;
        for (int team = 1; team <= teams; team++) {
            if (held[team] == dominators.count()) {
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
        dominators.reset();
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
        int[] held = dominators.held();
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
        return team >= 1 && team <= teams ? dominators.held()[team] : 0;
    }

    @Override
    public List<RoomMessages.DominatorState> dominators() {
        return dominators.states();
    }

    /** A tie at the time limit is a draw: holding has no "next lead" to wait for. */
    @Override
    public boolean overtime() {
        return false;
    }
}
