package io.tanio.gameserver.bot;

import io.tanio.game.data.Buff;
import io.tanio.game.data.Cannon;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.Values;
import io.tanio.gameserver.mode.GameMode;
import io.tanio.gameserver.sim.ItemSystem;
import io.tanio.gameserver.sim.Motion;
import io.tanio.gameserver.sim.ProgressionSystem;
import io.tanio.gameserver.world.IntList;
import io.tanio.gameserver.world.Shapes;
import io.tanio.gameserver.world.SpatialGrid;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.ViewBox;
import io.tanio.gameserver.world.World;
import java.util.Collections;
import java.util.List;
import java.util.SplittableRandom;

/**
 * The input of a bot in every tick (realtime-and-rooms.md §8, movement-and-physics.md §9). Once per second a bot looks for a
 * target within 30 u that a player at its place could see: enemy tanks with a connection before shapes. Then it steers, aims and
 * fires like a player,
 * with the same stats and rules, and it spends its points and chooses a class and a buff. It aims at where the enemy is, not
 * where it will be, so it can be beaten. All chance comes from the world's random: the same seed and the same inputs give the
 * same game.
 */
final class BotBrain {

    static final double SEARCH_RANGE = 30;
    static final long SEARCH_EVERY_TICKS = Protocol.TICK_RATE;
    static final double AIM_TURN_PER_TICK = Math.toRadians(300) * World.TICK;
    static final double BORDER_MARGIN = 5;
    /** RUN when the health is under 20 or under 1/8 of the maximum. */
    static final double RUN_HEALTH = 20;
    static final double RUN_HEALTH_SHARE = 1.0 / 8;
    /** FARM: half speed toward the shape, slow circles from 10 u, back away under 6 u. */
    static final double FARM_CIRCLE_FROM = 10;
    static final double FARM_BACK_UNDER = 6;
    static final double FARM_SPEED = 0.5;
    static final double FARM_CIRCLE_SPEED = 0.2;
    static final long DRONE_ATTACK_TICKS = 2L * Protocol.TICK_RATE;
    static final long DRONE_RECALL_TICKS = Protocol.TICK_RATE;
    /** HUNT: a new offset every 0.5–4 s; RUN: every 0.5 s. */
    static final int HUNT_OFFSET_MIN_TICKS = Protocol.TICK_RATE / 2;
    static final int HUNT_OFFSET_MAX_TICKS = 4 * Protocol.TICK_RATE;
    static final int RUN_OFFSET_TICKS = Protocol.TICK_RATE / 2;
    private static final double[] WANDER_TURNS_DEGREES = {0, 20, 50, 100};
    /** The distance bands of HUNT: band n is from LOW[n] to HIGH[n]. A band changes only 1 u beyond its border, so no zigzag. */
    private static final double[] BAND_LOW = {15, 12, 8, 6, 0};
    private static final double[] BAND_HIGH = {Double.MAX_VALUE, 15, 12, 8, 6};
    private static final double BAND_KEEP = 1;
    private static final double TURN = 2 * Math.PI;

    private final World world;
    private final ProgressionSystem progression;
    private final ItemSystem items;
    private final GameMode mode;
    private final SplittableRandom random;
    private final double borderLimit;
    private final List<ModeRules.Base> bases;
    private final IntList candidates = new IntList(64);

    BotBrain(World world, ProgressionSystem progression, ItemSystem items, GameMode mode) {
        this.world = world;
        this.progression = progression;
        this.items = items;
        this.mode = mode;
        this.random = world.random;
        this.borderLimit = world.rules.getTankBorder() - BORDER_MARGIN;
        this.bases = world.rules.hasTeams() ? world.rules.getTeams().safeBases() : Collections.<ModeRules.Base>emptyList();
    }

    /** Sets move, aim and fire of the bot for this tick. A dead bot does nothing: it leaves the room after this tick. */
    void think(Bot bot) {
        if (!bot.tank.alive) {
            return;
        }
        if (world.tick >= bot.nextSearchTick) {
            bot.nextSearchTick = world.tick + SEARCH_EVERY_TICKS;
            choose(bot);
            search(bot);
        } else if (!targetIsThere(bot)) {
            search(bot);
        }
        switch (bot.state) {
            case FARM:
                farm(bot);
                break;
            case HUNT:
            case RUN:
                fight(bot);
                break;
            default:
                wander(bot);
                break;
        }
    }

    // ---------------------------------------------------------------- choices

    /** Points by the plan, a random class when one may be chosen, a random buff from the buff level. */
    private void choose(Bot bot) {
        Tank tank = bot.tank;
        int maxPerStat = world.battle.getLevels().getMaxPointsPerStat();
        while (tank.unspent > 0) {
            int stat = bot.plan.nextStat(tank.points, maxPerStat);
            if (stat < 0 || !progression.addStat(tank, stat, 1)) {
                break;
            }
        }
        long choices = progression.classChoices(tank);
        if (choices != 0) {
            int pick = random.nextInt(Long.bitCount(choices));
            for (int index = 0; index < Long.SIZE; index++) {
                if ((choices & 1L << index) != 0 && pick-- == 0) {
                    progression.chooseClass(tank, index);
                    break;
                }
            }
        }
        List<Buff> buffs = world.data.getBuffs();
        if (progression.canChooseBuff(tank) && !buffs.isEmpty()) {
            progression.chooseBuff(tank, buffs.get(random.nextInt(buffs.size())).getIndex());
        }
    }

    // ---------------------------------------------------------------- targets

    private boolean targetIsThere(Bot bot) {
        switch (bot.state) {
            case FARM:
                return world.shapes.serial[bot.targetShape] == bot.targetSerial;
            case HUNT:
            case RUN:
                Tank enemy = world.tank(bot.targetTank);
                return enemy != null && enemy.alive && enemy.serial == bot.targetSerial && enemy.connected && items.sees(bot.tank, enemy)
                        && ViewBox.contains(enemy.x, enemy.z, bot.tank.x, bot.tank.z, bot.tank.tankClass.getViewFactor(), ViewBox.LEAVE_MARGIN);
            default:
                return true;
        }
    }

    /**
     * The nearest enemy tank in reach that it can see and hurt; if there's none, the nearest shape; else nothing. A tank without a
     * connection (lost, or its player left during a fight) isn't a target: it can't fight back.
     */
    private void search(Bot bot) {
        Tank me = bot.tank;
        double factor = me.tankClass.getViewFactor();
        Tank enemy = null;
        double best = SEARCH_RANGE * SEARCH_RANGE;
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank other = world.tanks[world.tankIds.get(i)];
            if (other == me || !other.alive || other.protectedNow || !other.connected || !mode.enemies(me.id, other.id)
                    || !items.sees(me, other) // a camouflaged tank is hidden from bots too
                    || baseNear(other.x, other.z, 0) != null) { // no shot goes into a base (game-modes.md §6)
                continue;
            }
            double d2 = distance2(me, other.x, other.z);
            if (d2 < best && ViewBox.contains(other.x, other.z, me.x, me.z, factor, 0)) {
                enemy = other;
                best = d2;
            }
        }
        if (enemy != null) {
            if (bot.targetTank != enemy.id || bot.targetSerial != enemy.serial) {
                bot.nextOffsetTick = world.tick;
                bot.band = -1;
            }
            if (bot.state != Bot.State.RUN) {
                bot.state = Bot.State.HUNT;
            }
            bot.targetTank = enemy.id;
            bot.targetShape = -1;
            bot.targetSerial = enemy.serial;
            return;
        }
        Shapes shapes = world.shapes;
        world.refreshStaticGrid();
        candidates.clear();
        world.staticGrid.query(me.x - SEARCH_RANGE, me.z - SEARCH_RANGE, me.x + SEARCH_RANGE, me.z + SEARCH_RANGE, candidates);
        int shape = -1;
        best = SEARCH_RANGE * SEARCH_RANGE;
        for (int i = 0; i < candidates.size(); i++) {
            int ref = candidates.get(i);
            int slot = SpatialGrid.index(ref);
            if (SpatialGrid.kind(ref) != SpatialGrid.SHAPE || !shapes.isThere(slot)) {
                continue;
            }
            double d2 = distance2(me, shapes.x[slot], shapes.z[slot]);
            if (d2 < best && ViewBox.contains(shapes.x[slot], shapes.z[slot], me.x, me.z, factor, 0)) {
                shape = slot;
                best = d2;
            }
        }
        if (shape < 0) {
            bot.forgetTarget();
            return;
        }
        bot.state = Bot.State.FARM;
        bot.targetTank = 0;
        bot.targetShape = shape;
        bot.targetSerial = shapes.serial[shape];
    }

    // ---------------------------------------------------------------- the states

    /** NORMAL: drives on and turns 0, 20, 50 or 100° per second, a new choice every second. Doesn't fire. */
    private void wander(Bot bot) {
        if (world.tick >= bot.nextWanderTick) {
            double degrees = WANDER_TURNS_DEGREES[random.nextInt(WANDER_TURNS_DEGREES.length)];
            bot.wanderTurn = Math.toRadians(random.nextBoolean() ? degrees : -degrees) * World.TICK;
            bot.nextWanderTick = world.tick + Protocol.TICK_RATE;
        }
        bot.heading = steer(bot, bot.heading + bot.wanderTurn, 1);
        turnAim(bot, bot.heading);
        bot.tank.firing = false;
        bot.dronesOut = false;
        bot.nextDroneSwitchTick = 0;
    }

    /** FARM: half speed to the shape; from 10 u slow circles at 20 % speed; under 6 u it backs away. Shoots the shape. */
    private void farm(Bot bot) {
        Tank me = bot.tank;
        Shapes shapes = world.shapes;
        double dx = shapes.x[bot.targetShape] - me.x;
        double dz = shapes.z[bot.targetShape] - me.z;
        double distance = Math.sqrt(dx * dx + dz * dz);
        double toShape = Math.atan2(dx, dz);
        if (distance > FARM_CIRCLE_FROM) {
            bot.heading = steer(bot, toShape, FARM_SPEED);
        } else if (distance >= FARM_BACK_UNDER) {
            bot.heading = steer(bot, toShape + bot.side * Math.PI / 2, FARM_CIRCLE_SPEED);
        } else {
            bot.heading = steer(bot, toShape + Math.PI, FARM_SPEED);
        }
        attack(bot, toShape);
    }

    /**
     * HUNT: full speed at an angle to the direct line that depends on the distance (approach, circle, back away), a new angle
     * every 0.5–4 s or when the distance band changes; the plan BODY always drives at the enemy to ram it. RUN (health under 20 or
     * under 1/8): away from the enemy, a random angle up to ±20° near and ±80° at 30 u, new every 0.5 s. Both shoot at the enemy.
     */
    private void fight(Bot bot) {
        Tank me = bot.tank;
        Tank enemy = world.tanks[bot.targetTank];
        double dx = enemy.x - me.x;
        double dz = enemy.z - me.z;
        double distance = Math.sqrt(dx * dx + dz * dz);
        double toEnemy = Math.atan2(dx, dz);
        boolean run = me.health < RUN_HEALTH || me.health < me.maxHealth * RUN_HEALTH_SHARE;
        Bot.State state = run ? Bot.State.RUN : Bot.State.HUNT;
        if (state != bot.state) {
            bot.state = state;
            bot.nextOffsetTick = world.tick;
            bot.band = -1;
        }
        if (run) {
            if (world.tick >= bot.nextOffsetTick) {
                double limit = Math.toRadians(20 + 60 * Math.min(1, distance / SEARCH_RANGE));
                bot.offset = between(-limit, limit);
                bot.nextOffsetTick = world.tick + RUN_OFFSET_TICKS;
            }
            bot.heading = steer(bot, toEnemy + Math.PI + bot.offset, 1);
        } else {
            int band = huntBand(distance, bot.band);
            if (world.tick >= bot.nextOffsetTick || band != bot.band) {
                bot.band = band;
                bot.offset = bot.plan == BotPlan.BODY ? Math.toRadians(between(-10, 10)) : huntOffset(band);
                bot.nextOffsetTick = world.tick + HUNT_OFFSET_MIN_TICKS + random.nextInt(HUNT_OFFSET_MAX_TICKS - HUNT_OFFSET_MIN_TICKS + 1);
            }
            bot.heading = steer(bot, toEnemy + bot.offset, 1);
        }
        attack(bot, toEnemy);
    }

    /**
     * 0: over 15 u, 1: 12–15, 2: 8–12, 3: 6–8, 4: under 6. The current band stays until the distance is 1 u beyond its border.
     *
     * @param current the band until now, −1 for none
     */
    static int huntBand(double distance, int current) {
        if (current >= 0 && distance > BAND_LOW[current] - BAND_KEEP && distance <= BAND_HIGH[current] + BAND_KEEP) {
            return current;
        }
        if (distance > 15) {
            return 0;
        }
        if (distance > 12) {
            return 1;
        }
        if (distance > 8) {
            return 2;
        }
        return distance > 6 ? 3 : 4;
    }

    /** The angle to the direct line for a band (movement-and-physics.md §9), to a random side. */
    private double huntOffset(int band) {
        double degrees;
        switch (band) {
            case 0:
                return Math.toRadians(between(-10, 10));
            case 1:
                degrees = between(30, 50);
                break;
            case 2:
                degrees = between(60, 90);
                break;
            case 3:
                degrees = between(90, 130);
                break;
            default:
                degrees = 120;
                break;
        }
        return Math.toRadians(random.nextBoolean() ? degrees : -degrees);
    }

    // ---------------------------------------------------------------- the input

    /**
     * Sets the move input: direction × strength. Within 5 u of the border a direction outward is turned back inside.
     *
     * @return the direction used
     */
    private double steer(Bot bot, double direction, double strength) {
        Tank me = bot.tank;
        double dirX = Motion.dirX(direction);
        double dirZ = Motion.dirZ(direction);
        ModeRules.Base base = baseNear(me.x, me.z, BORDER_MARGIN);
        if (base != null && base.getTeam() != me.team) { // never into an enemy base: away from its middle
            double awayX = me.x - (base.getMinX() + base.getMaxX()) / 2;
            double awayZ = me.z - (base.getMinZ() + base.getMaxZ()) / 2;
            if (awayX * dirX + awayZ * dirZ < 0) {
                double length = Math.max(1e-9, Math.sqrt(awayX * awayX + awayZ * awayZ));
                dirX = awayX / length;
                dirZ = awayZ / length;
            }
        }
        if (me.x > borderLimit && dirX > 0 || me.x < -borderLimit && dirX < 0) {
            dirX = -dirX;
        }
        if (me.z > borderLimit && dirZ > 0 || me.z < -borderLimit && dirZ < 0) {
            dirZ = -dirZ;
        }
        me.moveX = (int) Math.round(Motion.MOVE_SCALE * strength * dirX);
        me.moveZ = (int) Math.round(Motion.MOVE_SCALE * strength * dirZ);
        return Math.atan2(dirX, dirZ);
    }

    /** Turns the aim to the target and fires; drones attack for 2 s and come back for 1 s. */
    private void attack(Bot bot, double toTarget) {
        turnAim(bot, toTarget);
        Tank me = bot.tank;
        if (me.tankClass.getCannon() != Cannon.DRONES) {
            me.firing = true;
            return;
        }
        if (world.tick >= bot.nextDroneSwitchTick) {
            bot.dronesOut = !bot.dronesOut;
            bot.nextDroneSwitchTick = world.tick + (bot.dronesOut ? DRONE_ATTACK_TICKS : DRONE_RECALL_TICKS);
        }
        me.firing = bot.dronesOut;
    }

    /** The aim turns at most 300° per second. */
    private static void turnAim(Bot bot, double target) {
        double turn = normalize(target - bot.aim);
        bot.aim = normalize(bot.aim + Math.max(-AIM_TURN_PER_TICK, Math.min(AIM_TURN_PER_TICK, turn)));
        bot.tank.aim = Values.ang16(bot.aim);
    }

    /** The same angle in (−π, π]. */
    static double normalize(double angle) {
        double a = angle % TURN;
        if (a > Math.PI) {
            a -= TURN;
        } else if (a <= -Math.PI) {
            a += TURN;
        }
        return a;
    }

    /** The base within `margin` of this point, or null (none in modes without teams). */
    private ModeRules.Base baseNear(double x, double z, double margin) {
        for (int i = 0; i < bases.size(); i++) {
            ModeRules.Base b = bases.get(i);
            if (x >= b.getMinX() - margin && x <= b.getMaxX() + margin && z >= b.getMinZ() - margin && z <= b.getMaxZ() + margin) {
                return b;
            }
        }
        return null;
    }

    private double between(double min, double max) {
        return min + random.nextDouble() * (max - min);
    }

    private static double distance2(Tank me, double x, double z) {
        double dx = x - me.x;
        double dz = z - me.z;
        return dx * dx + dz * dz;
    }
}
