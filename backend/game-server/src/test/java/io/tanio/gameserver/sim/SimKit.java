package io.tanio.gameserver.sim;

import io.tanio.game.data.GameData;
import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.data.RuleSet;
import io.tanio.game.data.Stat;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Values;
import io.tanio.gameserver.mode.GameMode;
import io.tanio.gameserver.world.Profile;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A world for tests: tanks at chosen places, inputs held over many ticks, the tick steps in the order of the room. */
public final class SimKit {

    public static final GameData DATA = GameData.load();
    /** Every class unlocked, no bonus. */
    public static final long ALL_CLASSES = 0xFFFFFFFFL;

    public final World world;
    public final Simulation sim;
    /** Runs in every tick right before the systems (the bots think there) and right after them (bots join and leave). */
    public Runnable beforeStep = () -> { };
    public Runnable afterStep = () -> { };
    private final Map<Tank, int[]> held = new HashMap<>();
    private int seq;

    /** @param withShapes false: an empty map, for formula tests */
    public SimKit(long seed, boolean withShapes) {
        this(seed, withShapes ? DATA.mode(Mode.FFA) : withThings(0, 0));
    }

    public SimKit(long seed, ModeRules rules) {
        world = new World(DATA, rules, seed);
        boolean guild = rules.getMode().isClosed(); // a guild lineup of 5 with the mode's rule set
        sim = new Simulation(world, GameMode.of(rules.getMode(), world, guild ? 5 : 0, guild ? RuleSet.defaultOf(rules.getMode()) : null));
        sim.fillNewWorld();
    }

    /** The FFA rules with this many shapes and gems. */
    public static ModeRules withThings(int shapes, int gems) {
        ModeRules r = DATA.mode(Mode.FFA);
        return new ModeRules(r.getMode(), r.getMapHalfSize(), r.getTankBorder(), r.getSeats(), r.getSoftCap(), r.isRespawn(), shapes,
                r.getShapeFreeDistance(), r.getShapeTankDistance(), gems, r.getGemRespawnSeconds(), r.getTankSpawn(), r.getBots(), null,
                null, null, null, null, null, null);
    }

    /** The rules of 2 Teams with this many shapes and gems. */
    public static ModeRules teamsWithThings(int shapes, int gems) {
        return teamsWithThings(Mode.TEAMS2, shapes, gems);
    }

    /** The rules of Maze, with its walls, with this many shapes and gems. */
    public static ModeRules mazeWithThings(int shapes, int gems) {
        return teamsWithThings(Mode.MAZE, shapes, gems);
    }

    /** The rules of Maze with other walls (rows of '#' and '.', as in the mode file), and no shapes or gems. */
    public static ModeRules mazeOf(List<String> rows) {
        ModeRules r = DATA.mode(Mode.MAZE);
        return new ModeRules(r.getMode(), r.getMapHalfSize(), r.getTankBorder(), r.getSeats(), r.getSoftCap(), r.isRespawn(), 0,
                r.getShapeFreeDistance(), r.getShapeTankDistance(), 0, r.getGemRespawnSeconds(), r.getTankSpawn(), r.getBots(), null,
                null, null, null, null, new ModeRules.Maze(r.getMaze().getCellSize(), rows), null);
    }

    /** The rules of a team mode (2 Teams, 4 Teams, Tag, Domination, Guild War) with this many shapes and gems; every part copied. */
    public static ModeRules teamsWithThings(Mode mode, int shapes, int gems) {
        ModeRules r = DATA.mode(mode);
        return new ModeRules(r.getMode(), r.getMapHalfSize(), r.getTankBorder(), r.getSeats(), r.getSoftCap(), r.isRespawn(), shapes,
                r.getShapeFreeDistance(), r.getShapeTankDistance(), gems, r.getGemRespawnSeconds(), r.getTankSpawn(), r.getBots(),
                r.getTeams(), r.getMatch(), r.getDomination(), r.getGuildMatch(), r.getKills(), r.getMaze(), r.getClash());
    }

    /** The rules of Guild Clash with other points and goal, and no shapes or gems. */
    public static ModeRules clashOf(int pointsPerKill, int secondsPerPoint, int goal) {
        ModeRules r = DATA.mode(Mode.GUILD_CLASH);
        return new ModeRules(r.getMode(), r.getMapHalfSize(), r.getTankBorder(), r.getSeats(), r.getSoftCap(), r.isRespawn(), 0,
                r.getShapeFreeDistance(), r.getShapeTankDistance(), 0, r.getGemRespawnSeconds(), r.getTankSpawn(), r.getBots(),
                r.getTeams(), r.getMatch(), r.getDomination(), r.getGuildMatch(), r.getKills(), r.getMaze(),
                new ModeRules.Clash(pointsPerKill, secondsPerPoint, goal));
    }

    /** Moves shape `slot` to a place (a new world puts it somewhere at random). */
    public void putShape(int slot, double x, double z) {
        world.shapes.x[slot] = x;
        world.shapes.z[slot] = z;
        world.staticGridChanged = true;
    }

    public void putGem(int slot, double x, double z) {
        world.gems.x[slot] = x;
        world.gems.z[slot] = z;
        world.staticGridChanged = true;
    }

    /** Sets the health and stops the regeneration for a long time, so that a test can count the damage. */
    public void wound(Tank tank, double health) {
        tank.protectedNow = false;
        tank.health = health;
        tank.lastDamageTick = world.tick + 100_000;
    }

    /** The share of the difference to the target velocity that one tick keeps. */
    public double kept() {
        return world.battle.getMovement().keptAfter(World.TICK);
    }

    /** Ends the spawn protection, so that the tank can be hurt. */
    public void unprotect(Tank... tanks) {
        for (Tank tank : tanks) {
            tank.protectedNow = false;
        }
    }

    public Tank tank(int id, double x, double z) {
        return tank(id, x, z, false, new double[Stat.values().length]);
    }

    public Tank tank(int id, double x, double z, boolean bot, double[] bonusPct) {
        Tank tank = spawned(id, 0, bot, bonusPct);
        place(tank, x, z);
        return tank;
    }

    /** A tank of a team at a chosen place. */
    public Tank teamTank(int id, int team, double x, double z) {
        Tank tank = spawned(id, team, false, new double[Stat.values().length]);
        place(tank, x, z);
        return tank;
    }

    /** A tank where the spawn put it, as a join does: the team is set before the life starts. */
    public Tank spawned(int id, int team, boolean bot, double[] bonusPct) {
        Tank tank = new Tank(id, new Profile(bot ? 0 : 1000 + id, bot, "T" + id, id, 0, "", "", "", ALL_CLASSES, bonusPct));
        tank.connected = !bot;
        tank.team = team;
        world.addTank(tank);
        sim.lives().start(tank, 1);
        return tank;
    }

    public void place(Tank tank, double x, double z) {
        tank.x = x;
        tank.z = z;
        tank.prevX = x;
        tank.prevZ = z;
        tank.vx = 0;
        tank.vz = 0;
    }

    /** The tank gets this input in every tick from now on: move (−127 … 127), aim in degrees (clockwise from up), fire. */
    public void hold(Tank tank, int moveX, int moveZ, double aimDegrees, boolean fire) {
        held.put(tank, new int[] {moveX, moveZ, Values.ang16(Math.toRadians(aimDegrees)), fire ? 1 : 0});
    }

    public void release(Tank tank) {
        held.remove(tank);
    }

    /** Runs ticks like the room: tick + 1, events cleared, inputs arrive, then the systems. */
    public void ticks(int count) {
        for (int i = 0; i < count; i++) {
            world.tick++;
            world.events.clear();
            for (Map.Entry<Tank, int[]> entry : held.entrySet()) {
                int[] in = entry.getValue();
                entry.getKey().inputs.add(new ClientMessage.Input(seq++ & 0xFFFF, (int) world.tick & 0xFFFF, in[0], in[1], in[2], in[3]));
            }
            beforeStep.run();
            sim.step();
            afterStep.run();
        }
    }

    /** Sets skill points directly, as if they were spent. */
    public void points(Tank tank, Stat stat, int points) {
        tank.points[stat.ordinal()] = points;
        sim.stats().update(tank);
    }

    public void becomeClass(Tank tank, String classId, int level) {
        tank.level = level;
        tank.tankClass = DATA.getClasses().find(classId).orElseThrow(IllegalArgumentException::new);
        sim.stats().update(tank);
        tank.health = tank.maxHealth;
        tank.fireClock = Math.min(tank.fireClock, tank.reloadPeriod());
        sim.lives().resetDrones(tank);
    }
}
