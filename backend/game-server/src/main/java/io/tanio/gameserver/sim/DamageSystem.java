package io.tanio.gameserver.sim;

import static io.tanio.gameserver.world.SpatialGrid.BULLET;
import static io.tanio.gameserver.world.SpatialGrid.DRONE;
import static io.tanio.gameserver.world.SpatialGrid.GEM;
import static io.tanio.gameserver.world.SpatialGrid.SHAPE;
import static io.tanio.gameserver.world.SpatialGrid.TANK;

import io.tanio.game.data.BattleRules;
import io.tanio.game.data.Stat;
import io.tanio.game.protocol.Codes;
import io.tanio.game.result.EndReason;
import io.tanio.gameserver.mode.GameMode;
import io.tanio.gameserver.world.Bullets;
import io.tanio.gameserver.world.DroneSwarm;
import io.tanio.gameserver.world.Shapes;
import io.tanio.gameserver.world.SpatialGrid;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import io.tanio.gameserver.world.WorldEvents;
import java.util.Arrays;

/**
 * Step 7 of the tick: what the new contacts do, in their order (movement-and-physics.md §4, tank-classes.md §5, §6).
 *
 * <ul>
 * <li>Bullet → tank: Bullet Damage of the shot, push 3, costs 3 penetration. Bullet → shape: the damage, costs 1.5.</li>
 * <li>Bullet or drone ↔ enemy bullet or drone: each pays the other's penetration without the persistent bonus (D76), in its own
 * budget: cost = other's fight penetration × (own penetration / own fight penetration).</li>
 * <li>A drone hits like a bullet, with its owner's current damage (D89); a used-up drone comes back one reload later.</li>
 * <li>Tank ↔ tank: each loses the other's Body Damage, push 3 each. Tank → shape: the shape loses Body Damage, the tank 3 health,
 * push 10.</li>
 * <li>Bullet, drone or tank → gem: the tank collects it; a bullet flies on.</li>
 * <li>A protected tank takes no damage and no push: bullets and drones that hit it pay their cost, bodies do nothing (D121).</li>
 * <li>Kills and shapes pay exp only to the life that fired: kill exp = 0.25 × (victim's exp + 10), × 0.5 for a bot.</li>
 * </ul>
 */
public final class DamageSystem {

    private final World world;
    private final GameMode mode;
    private final CollisionSystem collisions;
    private final Lives lives;
    private final SpawnSystem spawner;
    private final BattleRules.BulletRules bulletRules;
    private final BattleRules.ContactRules contactRules;
    private final BattleRules.ExpRules expRules;
    private final double dronePush;
    /** The tick when a shape was last put into the list of hit shapes, so it's there once. */
    private final long[] shapeHitTick;

    public DamageSystem(World world, GameMode mode, CollisionSystem collisions, Lives lives, SpawnSystem spawner) {
        this.world = world;
        this.mode = mode;
        this.collisions = collisions;
        this.lives = lives;
        this.spawner = spawner;
        this.bulletRules = world.battle.getBullets();
        this.contactRules = world.battle.getContact();
        this.expRules = world.battle.getExp();
        this.dronePush = world.battle.getDrones().getPush();
        this.shapeHitTick = new long[world.shapes.count()];
        Arrays.fill(shapeHitTick, -1);
    }

    public void step() {
        for (int i = 0; i < collisions.contactA.size(); i++) {
            int a = collisions.contactA.get(i);
            int b = collisions.contactB.get(i);
            int index = SpatialGrid.index(a);
            switch (SpatialGrid.kind(a)) {
                case BULLET:
                    bulletHits(index, b);
                    break;
                case DRONE:
                    droneHits(world.tanks[index >> 4], index & 15, b);
                    break;
                case TANK:
                    bodyHits(world.tanks[index], b);
                    break;
                default:
                    break;
            }
        }
    }

    // ---------------------------------------------------------------- bullets

    private void bulletHits(int slot, int other) {
        Bullets b = world.bullets;
        if (b.ended[slot]) {
            return;
        }
        Tank owner = world.tank(b.ownerId[slot]);
        boolean credited = owner != null && owner.alive && owner.life == b.ownerLife[slot];
        int index = SpatialGrid.index(other);
        switch (SpatialGrid.kind(other)) {
            case TANK: {
                Tank victim = world.tanks[index];
                if (victim == null || !victim.alive) {
                    return;
                }
                payBullet(slot, bulletRules.getCostTank());
                hurtTank(victim, b.damage[slot], b.x[slot], b.z[slot], bulletRules.getPush(), owner, credited);
                break;
            }
            case SHAPE:
                if (world.shapes.isThere(index)) {
                    payBullet(slot, bulletRules.getCostShape());
                    hurtShape(index, b.damage[slot], owner, credited);
                }
                break;
            case BULLET:
                if (!b.ended[index]) {
                    double cost = b.penetrationFight[index] * fightRatio(b.penetration[slot], b.penetrationFight[slot]);
                    double otherCost = b.penetrationFight[slot] * fightRatio(b.penetration[index], b.penetrationFight[index]);
                    payBullet(slot, cost);
                    payBullet(index, otherCost);
                }
                break;
            case DRONE: {
                Tank droneOwner = world.tanks[index >> 4];
                int place = index & 15;
                if (droneOwner != null && droneOwner.alive && droneOwner.drones.isAlive(place)) {
                    DroneSwarm d = droneOwner.drones;
                    double cost = d.penetrationFight[place] * fightRatio(b.penetration[slot], b.penetrationFight[slot]);
                    double droneCost = b.penetrationFight[slot] * fightRatio(d.penetration[place], d.penetrationFight[place]);
                    payBullet(slot, cost);
                    payDrone(droneOwner, place, droneCost);
                }
                break;
            }
            case GEM:
                if (credited) {
                    takeGem(index, owner);
                }
                break;
            default:
                break;
        }
    }

    private void payBullet(int slot, double cost) {
        Bullets b = world.bullets;
        if (b.ended[slot]) {
            return;
        }
        b.used[slot] += cost;
        if (b.isUsedUp(slot)) {
            b.ended[slot] = true;
            WorldEvents events = world.events;
            events.bulletEndId.add(b.id[slot]);
            events.bulletEndX.add((int) Math.round(b.x[slot]));
            events.bulletEndZ.add((int) Math.round(b.z[slot]));
            events.bulletEndRange.add((int) Math.ceil(b.range[slot]));
        }
    }

    /** Own penetration / own fight penetration = 1 + the persistent bonus: the bonus doesn't help against bullets (D76). */
    private static double fightRatio(double penetration, double penetrationFight) {
        return penetrationFight > 0 ? penetration / penetrationFight : 1;
    }

    // ---------------------------------------------------------------- drones

    private void droneHits(Tank owner, int place, int other) {
        if (owner == null || !owner.alive || !owner.drones.isAlive(place)) {
            return;
        }
        DroneSwarm d = owner.drones;
        double damage = owner.stat(Stat.BULLET_DAMAGE);
        int index = SpatialGrid.index(other);
        switch (SpatialGrid.kind(other)) {
            case TANK: {
                Tank victim = world.tanks[index];
                if (victim == null || !victim.alive) {
                    return;
                }
                payDrone(owner, place, bulletRules.getCostTank());
                hurtTank(victim, damage, d.x[place], d.z[place], dronePush, owner, true);
                break;
            }
            case SHAPE:
                if (world.shapes.isThere(index)) {
                    payDrone(owner, place, bulletRules.getCostShape());
                    hurtShape(index, damage, owner, true);
                }
                break;
            case DRONE: {
                Tank otherOwner = world.tanks[index >> 4];
                int otherPlace = index & 15;
                if (otherOwner != null && otherOwner.alive && otherOwner.drones.isAlive(otherPlace)) {
                    DroneSwarm o = otherOwner.drones;
                    double cost = o.penetrationFight[otherPlace] * fightRatio(d.penetration[place], d.penetrationFight[place]);
                    double otherCost = d.penetrationFight[place] * fightRatio(o.penetration[otherPlace], o.penetrationFight[otherPlace]);
                    payDrone(owner, place, cost);
                    payDrone(otherOwner, otherPlace, otherCost);
                }
                break;
            }
            case GEM:
                takeGem(index, owner);
                break;
            default:
                break;
        }
    }

    private void payDrone(Tank owner, int place, double cost) {
        DroneSwarm d = owner.drones;
        if (!d.isAlive(place)) {
            return;
        }
        d.used[place] += cost;
        if (d.isUsedUp(place)) {
            d.aliveMask &= ~(1 << place);
            d.awayMask |= 1 << place;
            d.comeBackIn[place] = owner.reloadPeriod();
        }
    }

    // ---------------------------------------------------------------- bodies

    private void bodyHits(Tank tank, int other) {
        if (!tank.alive) {
            return;
        }
        int index = SpatialGrid.index(other);
        switch (SpatialGrid.kind(other)) {
            case TANK: {
                Tank enemy = world.tanks[index];
                if (enemy == null || !enemy.alive || tank.protectedNow || enemy.protectedNow) {
                    return;
                }
                // teammates push each other, without damage (game-modes.md §6); so does everybody in a warm-up
                if (!mode.enemies(tank.id, enemy.id) || world.peaceful) {
                    push(tank, enemy.x, enemy.z, contactRules.getRamPush());
                    push(enemy, tank.x, tank.z, contactRules.getRamPush());
                    break;
                }
                double toTank = enemy.stat(Stat.BODY_DAMAGE);
                double toEnemy = tank.stat(Stat.BODY_DAMAGE);
                damage(tank, toTank, true);
                damage(enemy, toEnemy, true);
                mode.tankHit(tank, enemy, toTank);
                mode.tankHit(enemy, tank, toEnemy);
                push(tank, enemy.x, enemy.z, contactRules.getRamPush());
                push(enemy, tank.x, tank.z, contactRules.getRamPush());
                int tankTeam = tank.team; // a dominator that changes hands in the first kill made the second for its old team
                int enemyTeam = enemy.team;
                if (tank.health <= 0) {
                    kill(tank, Codes.KILLER_TANK, enemy, enemy.alive, enemyTeam);
                }
                if (enemy.health <= 0) {
                    kill(enemy, Codes.KILLER_TANK, tank, tank.alive, tankTeam);
                }
                break;
            }
            case SHAPE: {
                Shapes shapes = world.shapes;
                if (!shapes.isThere(index) || tank.protectedNow) {
                    return;
                }
                double shapeX = shapes.x[index];
                double shapeZ = shapes.z[index];
                if (world.peaceful) {
                    push(tank, shapeX, shapeZ, contactRules.getShapePush()); // a warm-up: no damage, but no way through
                    return;
                }
                hurtShape(index, tank.stat(Stat.BODY_DAMAGE), tank, true);
                damage(tank, contactRules.getShapeDamage(), false);
                push(tank, shapeX, shapeZ, contactRules.getShapePush());
                if (tank.health <= 0) {
                    kill(tank, Codes.KILLER_SHAPE, null, false);
                }
                break;
            }
            case GEM:
                takeGem(index, tank);
                break;
            default:
                break;
        }
    }

    // ---------------------------------------------------------------- effects

    /** A bullet or drone hit: damage and push away from the hitter, unless the tank is protected or it is a warm-up. */
    private void hurtTank(Tank victim, double amount, double fromX, double fromZ, double pushSpeed, Tank attacker, boolean credited) {
        if (victim.protectedNow || world.peaceful) {
            return;
        }
        damage(victim, amount, true);
        mode.tankHit(victim, attacker, amount);
        reveal(attacker);
        push(victim, fromX, fromZ, pushSpeed);
        if (victim.health <= 0) {
            kill(victim, attacker == null ? Codes.KILLER_NONE : Codes.KILLER_TANK, attacker, credited);
        }
    }

    void damage(Tank tank, double amount, boolean byTank) {
        tank.health -= amount;
        tank.lastDamageTick = world.tick;
        if (byTank) {
            tank.lastTankDamageTick = world.tick;
        }
        reveal(tank);
    }

    /** Taking or dealing damage and taking a gem end a camouflage in this tick ({@link ItemSystem#step}). */
    private void reveal(Tank tank) {
        if (tank != null && tank.camouflaged) {
            tank.camouflageEndTick = Math.min(tank.camouflageEndTick, world.tick);
        }
    }

    /** Adds a push to the velocity, away from (fromX, fromZ). */
    private static void push(Tank tank, double fromX, double fromZ, double speed) {
        double dx = tank.x - fromX;
        double dz = tank.z - fromZ;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 1e-9) {
            dx = 0;
            dz = 1;
            length = 1;
        }
        tank.vx += dx / length * speed;
        tank.vz += dz / length * speed;
    }

    /** @param credited the killer's life is the one that fired: it gets the exp and the kill */
    void kill(Tank victim, int killerKind, Tank killer, boolean credited) {
        kill(victim, killerKind, killer, credited, killer == null ? 0 : killer.team);
    }

    /** @param killerTeam the killer's team at the kill (WorldEvents.deathKillerTeam) */
    private void kill(Tank victim, int killerKind, Tank killer, boolean credited, int killerTeam) {
        if (mode.keepsAlive(victim, killer)) {
            return; // a dominator changes hands instead (game-modes.md §8)
        }
        if (credited && killer != null && killer.alive && !killer.dominator) {
            double share = expRules.getKillShare() * (victim.exp + expRules.getKillBonus()) * (victim.isBot() ? expRules.getBotKillShare() : 1);
            killer.exp += share;
            if (victim.isBot()) {
                killer.botKills++;
            } else {
                killer.kills++;
            }
        }
        lives.end(victim, EndReason.KILLED, killerKind, killer);
        world.events.deathVictim.add(victim.id);
        world.events.deathKillerKind.add(killerKind);
        world.events.deathKiller.add(killer == null ? 0 : killer.id);
        world.events.deathKillerTeam.add(killerTeam);
    }

    /** In a warm-up a shape takes no damage, so nobody gets exp before the match. */
    private void hurtShape(int slot, double amount, Tank attacker, boolean credited) {
        if (world.peaceful) {
            return;
        }
        Shapes shapes = world.shapes;
        shapes.health[slot] -= amount;
        reveal(attacker);
        if (shapeHitTick[slot] != world.tick) {
            shapeHitTick[slot] = world.tick;
            world.events.shapeHit.add(slot);
        }
        if (shapes.health[slot] > 0) {
            return;
        }
        shapes.serial[slot] = 0;
        world.staticGridChanged = true;
        world.events.shapeDestroyed.add(slot);
        world.events.shapeDestroyedBy.add(attacker == null ? 0 : attacker.id);
        if (credited && attacker != null && attacker.alive && !attacker.dominator) {
            attacker.exp += shapes.type[slot].getExp();
            attacker.shapes++;
        }
    }

    /** Bots take no gems: gems are a reward for players, and a bot would take them away from the players (D130). */
    private void takeGem(int slot, Tank tank) {
        if (!world.gems.isThere(slot) || tank == null || !tank.alive || tank.isBot() || world.peaceful) {
            return; // in a warm-up the gems wait for the match
        }
        world.gems.serial[slot] = 0;
        world.gems.backAtTick[slot] = spawner.gemBackTick();
        world.staticGridChanged = true;
        world.events.gemTaken.add(slot);
        world.events.gemTakenBy.add(tank.id); // GemLeave names the tank: a camouflage ends, else that would show it
        reveal(tank);
        tank.gems++;
    }
}
