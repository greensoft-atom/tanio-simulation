package io.tanio.gameserver.mode;

import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import io.tanio.gameserver.world.WorldEvents;
import java.util.Arrays;
import java.util.List;

/**
 * Guild Clash (guild-battles.md §2, game-modes.md §12, D166, D178): three or four guilds in a closed room on the map of 4 Teams, and a
 * dominator in the centre ({@link Dominators}). A side gets clash.pointsPerKill for a kill of a tank of another side (by its
 * tanks, or by the centre while it holds it) and a point for every clash.secondsPerPoint of holding the centre, counted over the
 * match. The first side to clash.goal points wins; at the time limit the side with the most, a tie is a draw (no overtime). A side
 * that gave up (no connected player for match.forfeitSeconds) is out: no more points, the centre is neutral again if it held it, and
 * it can't win. Every side gets a place by its points, the sides that are out after the others: sides with as many share one, and a
 * winner by the goal or a forfeit is first.
 */
public final class GuildClashMode implements GameMode, MatchGoal {

    private final World world;
    private final int teams;
    private final ModeRules.Clash rules;
    private final long ticksPerPoint;
    private final Dominators centre;
    /** per team id: points in the running match */
    private final int[] points;
    /** per team id: ticks of holding the centre toward its next point */
    private final long[] holding;
    /** per team id: it gave up in this match */
    private final boolean[] out;
    private boolean running;
    private int winnerNow;

    public GuildClashMode(World world) {
        this.world = world;
        this.teams = world.rules.getTeams().count();
        this.rules = world.rules.getClash();
        this.ticksPerPoint = (long) rules.getSecondsPerPoint() * Protocol.TICK_RATE;
        this.centre = new Dominators(world);
        this.points = new int[teams + 1];
        this.holding = new long[teams + 1];
        this.out = new boolean[teams + 1];
    }

    @Override
    public Mode mode() {
        return Mode.GUILD_CLASH;
    }

    /** As in 4 Teams; the neutral centre (team 0) is an enemy of every side. A tank that left the room hurts everybody but itself. */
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
        return centre.newTanks();
    }

    @Override
    public void tankHit(Tank victim, Tank attacker, double amount) {
        centre.tankHit(victim, attacker, amount);
    }

    @Override
    public boolean keepsAlive(Tank victim, Tank killer) {
        return centre.keepsAlive(victim, killer);
    }

    /**
     * Step 11: the centre aims and fires; while the match runs, the kills of this tick (the deaths of steps 7 to 10, for the team
     * the killer had at the kill), the holding of the centre, then the goal.
     */
    @Override
    public void step(World world) {
        centre.step();
        if (!running) {
            return;
        }
        WorldEvents e = world.events;
        for (int i = 0; i < e.deathVictim.size(); i++) {
            int kind = e.deathKillerKind.get(i);
            int team = e.deathKillerTeam.get(i);
            Tank victim = world.tank(e.deathVictim.get(i));
            if ((kind == Codes.KILLER_TANK || kind == Codes.KILLER_MINE) && victim != null && team >= 1 && team <= teams
                    && team != victim.team && !out[team]) {
                points[team] += rules.getPointsPerKill();
            }
        }
        int[] held = centre.held();
        for (int team = 1; team <= teams; team++) {
            if (out[team]) {
                continue;
            }
            holding[team] += held[team];
            while (holding[team] >= ticksPerPoint) {
                holding[team] -= ticksPerPoint;
                points[team]++;
            }
        }
        winnerNow = leader(rules.getGoal());
    }

    // ---------------------------------------------------------------- MatchGoal

    @Override
    public void matchStarted() {
        Arrays.fill(points, 0);
        Arrays.fill(holding, 0);
        Arrays.fill(out, false);
        winnerNow = 0;
        centre.reset();
    }

    @Override
    public void setRunning(boolean running) {
        this.running = running;
    }

    /** The side that reached the goal; if two reach it in the same tick, the one with more points (as many: the match goes on). */
    @Override
    public int winnerNow() {
        return winnerNow;
    }

    /** The side with the most points; a tie: 0, a draw. */
    @Override
    public int winnerAtTime() {
        return leader(0);
    }

    /** Its points stay as they are; the centre is neutral again if the side holds it (also if a mine of its gave it back). */
    @Override
    public void sideOut(int team) {
        if (team >= 1 && team <= teams) {
            out[team] = true;
            centre.release(team);
        }
    }

    @Override
    public int score(int team) {
        return team >= 1 && team <= teams ? points[team] : 0;
    }

    @Override
    public int goal() {
        return rules.getGoal();
    }

    /** A tie at the time limit is a draw, with a shared place (D178). */
    @Override
    public boolean overtime() {
        return false;
    }

    @Override
    public List<RoomMessages.DominatorState> dominators() {
        return centre.states();
    }

    /**
     * The winner is first; every other side after the winner and the sides ahead of it: a side still in is ahead of a side that is
     * out, else the one with more points. A team without a side has 0 points and is out after forfeitSeconds.
     */
    @Override
    public int place(int team, int winner) {
        if (team < 1 || team > teams) {
            return 0;
        }
        if (team == winner) {
            return 1;
        }
        int place = 1;
        for (int other = 1; other <= teams; other++) {
            if (other != team && (other == winner || out[team] && !out[other] || out[team] == out[other]
                    && points[other] > points[team])) {
                place++;
            }
        }
        return Math.min(place, teams);
    }

    /** The one side still in with the most points, if it has at least so many; else 0. */
    private int leader(int atLeast) {
        int best = 0;
        boolean tie = false;
        for (int team = 1; team <= teams; team++) {
            if (out[team]) {
                continue;
            }
            if (best == 0 || points[team] > points[best]) {
                best = team;
                tie = false;
            } else if (points[team] == points[best]) {
                tie = true;
            }
        }
        return best == 0 || tie || points[best] < atLeast ? 0 : best;
    }
}
