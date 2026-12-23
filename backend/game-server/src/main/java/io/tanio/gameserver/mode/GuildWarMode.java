package io.tanio.gameserver.mode;

import io.tanio.game.data.Mode;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import io.tanio.gameserver.world.WorldEvents;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Guild War (guild-battles.md §2, D165, D174): two guilds in a closed room, with the bases of 2 Teams and the KILLS goal. The first
 * side to kills.perPlayer × the starters of the larger side (5 v 5: 30 kills) wins; at the time limit the side with more kills; a tie
 * goes into overtime, where the next kill wins (the room asks {@link #winnerAtTime} every tick). A kill is a death by a tank of the
 * other side, by its bullets, drones, body or mine; a base, a shape or a tank that left gives nobody a kill.
 */
public final class GuildWarMode implements GameMode, MatchGoal {

    private final World world;
    private final int teams;
    private final int goal;
    /** per team id: kills in the running match */
    private final int[] kills;
    private boolean running;
    private int winnerNow;

    /** @param largestSide the starters of the larger side of the lineup */
    public GuildWarMode(World world, int largestSide) {
        this.world = world;
        this.teams = world.rules.getTeams().count();
        this.goal = world.rules.getKills().getPerPlayer() * largestSide;
        this.kills = new int[teams + 1];
    }

    @Override
    public Mode mode() {
        return Mode.GUILD_WAR;
    }

    /** As in 2 Teams. A tank that left the room has no team any more: its last bullets still hurt everybody but itself. */
    @Override
    public boolean enemies(int tankA, int tankB) {
        if (tankA == tankB) {
            return false;
        }
        Tank a = world.tank(tankA);
        Tank b = world.tank(tankB);
        return a == null || b == null || a.team != b.team;
    }

    /** Step 11: the kills of this tick (the deaths of steps 7 to 10), then the goal. */
    @Override
    public void step(World world) {
        if (!running) {
            return;
        }
        WorldEvents e = world.events;
        for (int i = 0; i < e.deathVictim.size(); i++) {
            int kind = e.deathKillerKind.get(i);
            if (kind != Codes.KILLER_TANK && kind != Codes.KILLER_MINE) {
                continue;
            }
            Tank victim = world.tank(e.deathVictim.get(i));
            Tank killer = world.tank(e.deathKiller.get(i));
            if (victim != null && killer != null && killer.team >= 1 && killer.team <= teams && killer.team != victim.team) {
                kills[killer.team]++;
            }
        }
        winnerNow = leader(goal);
    }

    // ---------------------------------------------------------------- MatchGoal

    @Override
    public void matchStarted() {
        Arrays.fill(kills, 0);
        winnerNow = 0;
    }

    @Override
    public void setRunning(boolean running) {
        this.running = running;
    }

    /** The side that reached the goal; if two reach it in the same tick, the one with more kills (equal: the match goes on). */
    @Override
    public int winnerNow() {
        return winnerNow;
    }

    /** The side with the most kills; a tie: 0 (overtime, or a draw after it). */
    @Override
    public int winnerAtTime() {
        return leader(0);
    }

    @Override
    public int score(int team) {
        return team >= 1 && team <= teams ? kills[team] : 0;
    }

    @Override
    public int goal() {
        return goal;
    }

    @Override
    public List<RoomMessages.DominatorState> dominators() {
        return Collections.emptyList();
    }

    /** The one side with the most kills, if it has at least so many; else 0. */
    private int leader(int atLeast) {
        int best = 1;
        boolean tie = false;
        for (int team = 2; team <= teams; team++) {
            if (kills[team] > kills[best]) {
                best = team;
                tie = false;
            } else if (kills[team] == kills[best]) {
                tie = true;
            }
        }
        return tie || kills[best] < atLeast ? 0 : best;
    }
}
