package io.tanio.gameserver.sim;

import io.tanio.game.data.Cannon;
import io.tanio.game.data.DroneSet;
import io.tanio.game.data.Levels;
import io.tanio.game.data.TankClass;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.result.EndReason;
import io.tanio.gameserver.world.EndedLife;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.Arrays;

/**
 * The start and the end of a life (progression.md §2, realtime-and-rooms.md §9). A life starts as Simple at a level (1 at the
 * join, the respawn level after a death) with that level's exp and points, protected for 10 s. Every end makes an
 * {@link EndedLife}: the room turns it into LifeEnd and a result.
 */
public final class Lives {

    private final World world;
    private final TankStats stats;
    private final SpawnSystem spawner;
    private final Levels levels;
    private final int startLevel;
    private final double droneSquareRadius;
    private final double droneTriangleRadius;

    public Lives(World world, TankStats stats, SpawnSystem spawner) {
        this.world = world;
        this.stats = stats;
        this.spawner = spawner;
        this.levels = world.battle.getLevels();
        this.startLevel = world.rules.startLevel();
        // a square drone hits like a circle of the same area (chosen by the assistant, D121)
        this.droneSquareRadius = world.battle.getDrones().getSquareSide() / Math.sqrt(Math.PI);
        this.droneTriangleRadius = world.battle.getDrones().getTriangleRadius();
    }

    public void start(Tank tank, int level) {
        tank.life++;
        tank.serial = world.nextSerial();
        tank.alive = true;
        tank.startedAt = world.now;
        tank.startTick = world.tick;
        tank.startLevel = level;
        tank.level = level;
        tank.maxLevel = level;
        tank.exp = levels.totalExp(level);
        tank.startExp = tank.exp;
        Arrays.fill(tank.points, 0);
        tank.unspent = levels.skillPointsAt(level);
        tank.buff = Tank.NO_BUFF;
        tank.tankClass = world.data.getClasses().root();
        // equipment: the effects belong to a life, the uses left and the cooldowns to the visit (D152)
        tank.camouflaged = false;
        tank.scopeEndTick = 0;
        tank.levelUpUsedInLife = false;
        Arrays.fill(tank.itemsUsed, 0);
        tank.maxHealth = 0;
        tank.health = 0;
        stats.update(tank);
        tank.health = tank.maxHealth;
        double[] place = spawner.tankPlace(tank.radius, tank.team);
        tank.x = place[0];
        tank.z = place[1];
        tank.prevX = tank.x;
        tank.prevZ = tank.z;
        tank.vx = 0;
        tank.vz = 0;
        tank.moveX = 0;
        tank.moveZ = 0;
        tank.firing = false;
        tank.inputs.clearWaiting();
        tank.fireClock = tank.reloadPeriod();
        resetDrones(tank);
        tank.protectedNow = true;
        tank.protectionEndTick = world.tick + Math.round(world.battle.getTank().getProtectionSeconds() * Protocol.TICK_RATE);
        tank.lastDamageTick = Long.MIN_VALUE / 2;
        tank.lastTankDamageTick = Long.MIN_VALUE / 2;
        tank.lastActivityTick = world.tick;
        tank.idle = false;
        tank.kills = 0;
        tank.botKills = 0;
        tank.shapes = 0;
        tank.gems = 0;
        tank.activeTicks = 0;
        world.events.lifeStarted.add(tank.id);
    }

    /** The battle level of a new life in the room: 1, in the guild modes 15 (D165). */
    public int startLevel() {
        return startLevel;
    }

    /** The next life after a death: max(1, ⌊(level − 1) × 0.5⌋), but at least the start level. */
    public int respawnLevel(Tank tank) {
        return Math.max(startLevel, levels.respawnLevel(tank.deathLevel));
    }

    /**
     * Ends the life. Exp and gems are kept in the result whatever the reason.
     *
     * @param killer the tank whose bullet, drone or body killed, or null
     * @return the ended life, or null if the tank wasn't alive
     */
    public EndedLife end(Tank tank, EndReason reason, int killerKind, Tank killer) {
        if (!tank.alive) {
            return null;
        }
        tank.alive = false;
        tank.scopeEndTick = 0; // effects end with the life; the camouflage ends in ItemSystem.step, with the stats
        tank.deathTick = world.tick;
        tank.deathLevel = tank.level;
        tank.drones.reset(0, 0);
        long score = (long) Math.floor(tank.exp);
        long earned = Math.max(0, score - (long) Math.floor(tank.startExp));
        long killerAccount = killer == null || killer.isBot() ? 0 : killer.accountId();
        EndedLife ended = new EndedLife(tank, tank.team, reason, killerKind, killer == null ? 0 : killer.id, killerAccount, tank.startedAt,
                world.now, score, earned, tank.maxLevel, tank.kills, tank.botKills, tank.shapes, tank.gems,
                tank.activeTicks / Protocol.TICK_RATE,
                startsAgain(reason) ? startLevel : Math.max(startLevel, levels.respawnLevel(tank.level)), tank.itemsUsed.clone(), null);
        world.events.endedLives.add(ended);
        return ended;
    }

    /** A match starts or ended: the next life starts with the next match, at the start level (game-modes.md §8). */
    private static boolean startsAgain(EndReason reason) {
        return reason == EndReason.MATCH_END || reason == EndReason.MATCH_START;
    }

    /** No drones; a drone class gets its new ones one by one from now on (tank-classes.md §8, rule 12). */
    public void resetDrones(Tank tank) {
        TankClass tankClass = tank.tankClass;
        if (tankClass.getCannon() != Cannon.DRONES) {
            tank.drones.reset(0, 0);
            return;
        }
        DroneSet set = tankClass.getDrones();
        tank.drones.reset(set.getCount(), set.getShape() == DroneSet.Shape.SQUARE ? droneSquareRadius : droneTriangleRadius);
        tank.fireClock = 0;
    }
}
