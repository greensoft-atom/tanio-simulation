package io.tanio.gameserver.bot;

import io.tanio.game.data.ModeRules;
import io.tanio.game.data.Range;
import io.tanio.game.data.Stat;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.result.EndReason;
import io.tanio.gameserver.sim.Lives;
import io.tanio.gameserver.sim.Simulation;
import io.tanio.gameserver.world.Profile;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * The bots of one room (realtime-and-rooms.md §8, D129): who joins, who leaves, and the input of each bot. Plain Java like the
 * world; the room calls {@link #think()} before the simulation and {@link #update} after it, on its worker thread.
 *
 * <ul>
 * <li>A room with at least one connected human gets a bot every 2–5 s (the mode's {@code bots.joinSeconds}) until it has
 *     {@code bots.fill-to} tanks, seats held for humans counted. Bots take no seats.</li>
 * <li>A bot leaves at its death, in the same tick. So it never comes back while the room is full, and the switch
 *     {@code bots.enabled} turns the bots off at their next death.</li>
 * <li>Without humans every bot leaves at once. Above {@code seats} tanks, bots with the lowest level leave at once, so a
 *     human never waits for a bot.</li>
 * </ul>
 */
public final class Bots {

    private static final int NAME_TRIES = 10;
    private static final int TAG_MIN = 1000;
    private static final int TAG_MAX = 9999;

    private final World world;
    private final Lives lives;
    private final BotBrain brain;
    private final ModeRules.Bots rules;
    private final SplittableRandom random;
    private final long allClasses;
    /** In the order of joining. */
    private final List<Bot> bots = new ArrayList<>();
    /** When the next bot joins; −1 while the room needs none. */
    private long nextJoinTick = -1;

    public Bots(World world, Simulation sim) {
        this.world = world;
        this.lives = sim.lives();
        this.brain = new BotBrain(world, sim.progression(), sim.items(), sim.mode());
        this.rules = world.rules.getBots();
        this.random = world.random;
        int classes = world.data.getClasses().all().size();
        this.allClasses = classes >= Long.SIZE ? -1L : (1L << classes) - 1;
    }

    /** Step 2 for the bots: move, aim and fire of this tick. */
    public void think() {
        for (int i = 0; i < bots.size(); i++) {
            brain.think(bots.get(i));
        }
    }

    /**
     * Step 12 for the bots: the dead leave, then the rules of the class comment, then maybe one joins.
     *
     * @param humans    the players of the room, connected or not
     * @param connected the players with a connection: without one, no bot joins
     * @param held      seats held for humans who come within 30 s: bots don't fill them, so none must leave when they come
     * @param enabled   the switch bots.enabled
     * @param fillTo    the switch bots.fill-to: the tanks that a room with humans should have
     * @param seats     the most tanks of the room
     */
    public void update(int humans, int connected, int held, boolean enabled, int fillTo, int seats) {
        for (int i = bots.size() - 1; i >= 0; i--) {
            if (!bots.get(i).tank.alive) {
                leave(i);
            }
        }
        if (humans == 0) {
            while (!bots.isEmpty()) {
                leave(bots.size() - 1);
            }
        }
        while (world.tankCount() > seats && !bots.isEmpty()) {
            leave(lowestLevel());
        }
        if (!rules.isAllowed() || !enabled || connected == 0 || world.tankCount() + held >= Math.min(fillTo, seats)) {
            nextJoinTick = -1;
        } else if (nextJoinTick < 0) {
            nextJoinTick = world.tick + joinDelayTicks();
        } else if (world.tick >= nextJoinTick) {
            join();
            nextJoinTick = world.tick + joinDelayTicks();
        }
    }

    /**
     * Step 12 for the bots of a team mode (game-modes.md §6, D142): bots even out the teams. Each team should have max(humans and
     * held seats of the larger team, fill-to / teams) tanks, at most a team's seats. A team above that loses its lowest bot at once
     * (so a human who joins replaces it); a team below gets one bot every 2–5 s, the team that lacks most first. The dead leave and
     * a room without humans has no bots, as in FFA.
     *
     * @param humans per team id (index 0 unused): the players, connected or not
     * @param held   per team id: seats held for humans who come within 30 s
     */
    public void updateTeams(int[] humans, int[] held, int connected, boolean enabled, int fillTo, ModeRules.Teams teams) {
        for (int i = bots.size() - 1; i >= 0; i--) {
            if (!bots.get(i).tank.alive) {
                leave(i);
            }
        }
        int larger = 0;
        int allHumans = 0;
        for (int team = 1; team < humans.length; team++) {
            larger = Math.max(larger, humans[team] + held[team]);
            allHumans += humans[team];
        }
        if (allHumans == 0) {
            while (!bots.isEmpty()) {
                leave(bots.size() - 1);
            }
        }
        int target = Math.min(teams.getSeatsPerTeam(), Math.max(larger, fillTo / teams.count()));
        int lacking = 0;
        int most = 0;
        for (int team = 1; team < humans.length; team++) {
            int humansHere = humans[team] + held[team];
            while (humansHere + botsOf(team) > Math.max(target, humansHere) && botsOf(team) > 0) {
                leave(lowestLevel(team));
            }
            int gap = target - humansHere - botsOf(team);
            if (gap > most) {
                most = gap;
                lacking = team;
            }
        }
        if (!rules.isAllowed() || !enabled || connected == 0 || lacking == 0) {
            nextJoinTick = -1;
        } else if (nextJoinTick < 0) {
            nextJoinTick = world.tick + joinDelayTicks();
        } else if (world.tick >= nextJoinTick) {
            join(lacking);
            nextJoinTick = world.tick + joinDelayTicks();
        }
    }

    public int count() {
        return bots.size();
    }

    private int botsOf(int team) {
        int count = 0;
        for (int i = 0; i < bots.size(); i++) {
            if (bots.get(i).tank.team == team) {
                count++;
            }
        }
        return count;
    }

    /** The bot with the lowest level; of equal ones the one that joined last. */
    private int lowestLevel() {
        return lowestLevel(-1);
    }

    /** @param team only bots of this team; −1 for all */
    private int lowestLevel(int team) {
        int found = -1;
        for (int i = 0; i < bots.size(); i++) {
            Tank tank = bots.get(i).tank;
            if ((team < 0 || tank.team == team) && (found < 0 || tank.level <= bots.get(found).tank.level)) {
                found = i;
            }
        }
        return found;
    }

    /** @return the new bot, or null if no tank id is free */
    Bot join() {
        return join(0);
    }

    /** @param team the bot's team; 0 without teams */
    Bot join(int team) {
        int id = world.freeTankId();
        if (id == 0) {
            return null;
        }
        Profile profile = new Profile(0, true, name(), TAG_MIN + random.nextInt(TAG_MAX - TAG_MIN + 1), 0, "", "", "", allClasses,
                new double[Stat.values().length]);
        Tank tank = new Tank(id, profile);
        tank.team = team;
        tank.connected = true;
        world.addTank(tank);
        lives.start(tank, 1);
        BotPlan[] plans = BotPlan.values();
        Bot bot = new Bot(tank, plans[random.nextInt(plans.length)], world.tick);
        bot.side = random.nextBoolean() ? 1 : -1;
        bot.heading = (random.nextDouble() * 2 - 1) * Math.PI;
        bot.aim = bot.heading;
        bot.nextSearchTick = world.tick;
        bots.add(bot);
        return bot;
    }

    /** A bot that is still alive ends its life first; there's no result for a bot. */
    private void leave(int index) {
        Bot bot = bots.remove(index);
        lives.end(bot.tank, EndReason.LEFT, Codes.KILLER_NONE, null);
        world.removeTank(bot.tank);
    }

    /** A name of bot-names.json that no other tank of the room has, if one is found within a few tries. */
    private String name() {
        List<String> names = world.data.getBotNames();
        String name = names.get(random.nextInt(names.size()));
        for (int tries = 1; tries < NAME_TRIES && isUsed(name); tries++) {
            name = names.get(random.nextInt(names.size()));
        }
        return name;
    }

    private boolean isUsed(String name) {
        for (int i = 0; i < world.tankIds.size(); i++) {
            if (world.tanks[world.tankIds.get(i)].profile.getNickname().equals(name)) {
                return true;
            }
        }
        return false;
    }

    private long joinDelayTicks() {
        Range seconds = rules.getJoinSeconds();
        double delay = seconds.getMin() + random.nextDouble() * (seconds.getMax() - seconds.getMin());
        return Math.max(1, Math.round(delay * Protocol.TICK_RATE));
    }

    // ---------------------------------------------------------------- for tests

    List<Bot> list() {
        return bots;
    }
}
