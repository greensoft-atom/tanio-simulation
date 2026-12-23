package io.tanio.gameserver.mode;

import io.tanio.game.data.Mode;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.gameserver.world.Bullets;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import io.tanio.gameserver.world.WorldEvents;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Tag (game-modes.md §10, D166, D176): two teams. While the match runs, a tank killed by a tank of the other team (its bullets,
 * drones, body or mine) is on the killer's team at once, and starts its next life there; its mines and bullets go. The match ends
 * when one team has every player of the room (GOAL); at the time limit the larger team wins, a tie is a draw. Every match starts
 * with the teams dealt again, evenly. The bases are only where the teams spawn ({@code teams.spawnAreas}): no base defense, shots
 * pass.
 */
public final class TagMode implements GameMode, MatchGoal {

    private final World world;
    private final int teams;
    private boolean running;

    public TagMode(World world) {
        this.world = world;
        this.teams = world.rules.getTeams().count();
    }

    @Override
    public Mode mode() {
        return Mode.TAG;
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

    /**
     * Step 11: the deaths of this tick (steps 7 to 10) by a tank of the other team move the dead tank to the killer's team, the team
     * the killer had at the kill: so two tanks that kill each other swap, and the order of the deaths changes nothing.
     */
    @Override
    public void step(World world) {
        if (!running) {
            return;
        }
        WorldEvents e = world.events;
        int deaths = e.deathVictim.size();
        int[] newTeam = new int[deaths];
        for (int i = 0; i < deaths; i++) {
            int kind = e.deathKillerKind.get(i);
            Tank victim = world.tank(e.deathVictim.get(i));
            Tank killer = world.tank(e.deathKiller.get(i));
            int team = e.deathKillerTeam.get(i);
            if ((kind == Codes.KILLER_TANK || kind == Codes.KILLER_MINE) && victim != null && !victim.alive && killer != null
                    && team >= 1 && team <= teams && team != victim.team) {
                newTeam[i] = team;
            }
        }
        for (int i = 0; i < deaths; i++) {
            if (newTeam[i] > 0) {
                changeTeam(world.tank(e.deathVictim.get(i)), newTeam[i]);
            }
        }
    }

    // ---------------------------------------------------------------- MatchGoal

    /**
     * A new match, or the room waits again: the teams are dealt again (the last match ended with one team). The players by battle
     * level, the highest first, in the order 1, 2, 2, 1, 1, 2, …, so both teams get as many and about as strong; then the lower tank
     * id first. The room starts the new lives after this, in the new bases.
     */
    @Override
    public void matchStarted() {
        List<Tank> players = players();
        players.sort((a, b) -> a.level != b.level ? Integer.compare(b.level, a.level) : Integer.compare(a.id, b.id));
        for (int i = 0; i < players.size(); i++) {
            int team = i % 4 == 0 || i % 4 == 3 ? 1 : 2;
            if (players.get(i).team != team) {
                changeTeam(players.get(i), team);
            }
        }
    }

    @Override
    public void setRunning(boolean running) {
        this.running = running;
    }

    /** The team that has every player of the room; 0 while both have some (or the room is empty). */
    @Override
    public int winnerNow() {
        int[] count = counts();
        int withPlayers = 0;
        int team = 0;
        for (int t = 1; t <= teams; t++) {
            if (count[t] > 0) {
                withPlayers++;
                team = t;
            }
        }
        return withPlayers == 1 ? team : 0;
    }

    /** The larger team; a tie: 0, a draw (Tag has no overtime). */
    @Override
    public int winnerAtTime() {
        int[] count = counts();
        int best = 1;
        boolean tie = false;
        for (int t = 2; t <= teams; t++) {
            if (count[t] > count[best]) {
                best = t;
                tie = false;
            } else if (count[t] == count[best]) {
                tie = true;
            }
        }
        return tie ? 0 : best;
    }

    /** The players of the team, connected or not (ModeState.TeamState.score). */
    @Override
    public int score(int team) {
        return team >= 1 && team <= teams ? counts()[team] : 0;
    }

    @Override
    public List<RoomMessages.DominatorState> dominators() {
        return Collections.emptyList();
    }

    /** The room deals its teams again for every match and books a player's play on its first team (Match, D176). */
    @Override
    public boolean changesTeams() {
        return true;
    }

    /** Its mines and its bullets in flight go: with the new team they would hurt (and tag) its old teammates. */
    private void changeTeam(Tank tank, int team) {
        tank.team = team;
        world.mines.removeOf(tank);
        Bullets b = world.bullets;
        WorldEvents events = world.events;
        for (int slot = 0; slot < b.size(); slot++) {
            if (!b.ended[slot] && b.ownerId[slot] == tank.id) {
                b.ended[slot] = true;
                events.bulletEndId.add(b.id[slot]);
                events.bulletEndX.add((int) Math.round(b.x[slot]));
                events.bulletEndZ.add((int) Math.round(b.z[slot]));
                events.bulletEndRange.add((int) Math.ceil(b.range[slot]));
            }
        }
        if (!events.teamChanged.contains(tank.id)) {
            events.teamChanged.add(tank.id);
        }
    }

    /** The tanks of players in the room, alive, dead or waiting (Tag has no bots). */
    private List<Tank> players() {
        List<Tank> list = new ArrayList<>(world.tankIds.size());
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (!tank.isBot() && !tank.dominator) {
                list.add(tank);
            }
        }
        return list;
    }

    /** Per team id (index 0 unused): the players in the room. */
    private int[] counts() {
        int[] count = new int[teams + 1];
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (!tank.isBot() && !tank.dominator && tank.team >= 1 && tank.team <= teams) {
                count[tank.team]++;
            }
        }
        return count;
    }
}
