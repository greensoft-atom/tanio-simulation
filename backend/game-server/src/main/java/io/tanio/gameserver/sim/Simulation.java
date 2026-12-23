package io.tanio.gameserver.sim;

import io.tanio.gameserver.mode.GameMode;
import io.tanio.gameserver.mode.ModeTank;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;

/**
 * Steps 2–11 of the tick (realtime-and-rooms.md §5.3), always in this order, so the same seed and the same inputs give the
 * same world. The room does step 1 (inbox) before, and steps 12 (lives) and 13 (send) after.
 */
public final class Simulation {

    private final World world;
    private final GameMode mode;
    private final TankStats stats;
    private final Motion motion;
    private final SpawnSystem spawner;
    private final Lives lives;
    private final InputSystem inputs;
    private final WeaponSystem weapons;
    private final MovementSystem movement;
    private final ProjectileSystem projectiles;
    private final CollisionSystem collisions;
    private final DamageSystem damage;
    private final BaseSystem bases;
    private final HealthSystem health;
    private final ItemSystem items;
    private final ProgressionSystem progression;

    public Simulation(World world, GameMode mode) {
        this.world = world;
        this.mode = mode;
        this.stats = new TankStats(world.data);
        this.motion = new Motion(world.battle, world.rules.getTankBorder(), world.walls);
        this.spawner = new SpawnSystem(world);
        this.lives = new Lives(world, stats, spawner);
        this.inputs = new InputSystem(world);
        this.weapons = new WeaponSystem(world);
        this.movement = new MovementSystem(world, motion);
        this.projectiles = new ProjectileSystem(world, motion);
        this.collisions = new CollisionSystem(world, mode);
        this.damage = new DamageSystem(world, mode, collisions, lives, spawner);
        this.bases = new BaseSystem(world, damage);
        this.health = new HealthSystem(world);
        this.progression = new ProgressionSystem(world, stats, lives);
        this.items = new ItemSystem(world, mode, stats, damage);
    }

    /** A new room: shapes and gems at their places, then the tanks of the mode (the dominators), unprotected and at full health. */
    public void fillNewWorld() {
        spawner.fillNewWorld();
        for (ModeTank modeTank : mode.newTanks()) {
            Tank tank = modeTank.getTank();
            lives.start(tank, modeTank.getLevel());
            tank.tankClass = modeTank.getTankClass();
            stats.update(tank);
            tank.health = tank.maxHealth;
            tank.protectedNow = false;
            tank.x = modeTank.getX();
            tank.z = modeTank.getZ();
            tank.prevX = tank.x;
            tank.prevZ = tank.z;
        }
    }

    public void step() {
        inputs.step();
        weapons.step();
        movement.step();
        projectiles.step();
        bases.shots();
        collisions.step();
        damage.step();
        health.step();
        bases.tanks();
        items.step();
        progression.step();
        spawner.step();
        mode.step(world);
    }

    public World world() {
        return world;
    }

    public GameMode mode() {
        return mode;
    }

    public Lives lives() {
        return lives;
    }

    public ItemSystem items() {
        return items;
    }

    public ProgressionSystem progression() {
        return progression;
    }

    public TankStats stats() {
        return stats;
    }

    public Motion motion() {
        return motion;
    }
}
