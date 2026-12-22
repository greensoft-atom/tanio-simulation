package io.tanio.gameserver.sim;

import io.tanio.game.data.BattleRules;
import io.tanio.game.data.Point;
import io.tanio.game.data.Stat;
import io.tanio.game.protocol.Values;
import io.tanio.gameserver.world.Bullets;
import io.tanio.gameserver.world.DroneSwarm;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.List;

/**
 * Step 5 of the tick: where bullets and drones are now.
 *
 * <p>A bullet's place is the distance formula of its age (movement-and-physics.md §3, rule 2), not a sum of steps, so server and
 * client agree whatever their frame rate. It ends after 5 s, or one tick after it reached its range: in that tick it stops at
 * the range and can still hit. Ends by lifetime and range aren't sent; the client knows them.
 *
 * <p>A drone moves toward its target point by rule 12: the target is ahead of the tank while it fires, else the drone's place on
 * the ring; each tick it covers the share 1 − e^(−0.1 × Bullet Speed × 0.05) of the way.
 */
public final class ProjectileSystem {

    private final World world;
    private final BattleRules.BulletRules bulletRules;
    private final BattleRules.DroneRules droneRules;
    private final Motion motion;

    public ProjectileSystem(World world, Motion motion) {
        this.world = world;
        this.bulletRules = world.battle.getBullets();
        this.droneRules = world.battle.getDrones();
        this.motion = motion;
    }

    public void step() {
        bullets();
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (tank.alive && tank.drones.aliveMask != 0) {
                drones(tank);
            }
        }
    }

    private void bullets() {
        Bullets bullets = world.bullets;
        double lifetime = bulletRules.getLifetimeSeconds();
        for (int slot = 0; slot < bullets.size(); slot++) {
            double age = (world.tick - bullets.startTick[slot]) * World.TICK;
            boolean rangeReached = age > 0 && bulletRules.distance(bullets.speed[slot], age - World.TICK) >= bullets.range[slot];
            if (age >= lifetime - 1e-9 || rangeReached) {
                bullets.ended[slot] = true;
            }
        }
        bullets.removeEnded();
        for (int slot = 0; slot < bullets.size(); slot++) {
            double age = (world.tick - bullets.startTick[slot]) * World.TICK;
            double distance = Math.min(bulletRules.distance(bullets.speed[slot], age), bullets.range[slot]);
            bullets.prevX[slot] = bullets.x[slot];
            bullets.prevZ[slot] = bullets.z[slot];
            bullets.x[slot] = bullets.startX[slot] + bullets.dirX[slot] * distance;
            bullets.z[slot] = bullets.startZ[slot] + bullets.dirZ[slot] * distance;
        }
    }

    private void drones(Tank tank) {
        DroneSwarm drones = tank.drones;
        double kept = motion.droneKept(tank.stat(Stat.BULLET_SPEED));
        double aim = Values.ang16ToRadians(tank.aim);
        double reach = droneRules.getReach() * tank.scale;
        double offsetScale = droneRules.getOffsetScale() * tank.scale;
        double ringRadius = droneRules.getRingRadius() * tank.scale * tank.scale;
        List<Point> offsets = droneRules.getOffsets();
        for (int place = 0; place < drones.places; place++) {
            if (!drones.isAlive(place)) {
                continue;
            }
            double targetX;
            double targetZ;
            if (tank.firing) {
                targetX = reach * Motion.dirX(aim) + offsetScale * offsets.get(place).getX();
                targetZ = reach * Motion.dirZ(aim) + offsetScale * offsets.get(place).getZ();
            } else {
                double angle = WeaponSystem.ringAngle(place, drones.places);
                targetX = ringRadius * Motion.dirX(angle);
                targetZ = ringRadius * Motion.dirZ(angle);
            }
            drones.relX[place] = targetX + (drones.relX[place] - targetX) * kept;
            drones.relZ[place] = targetZ + (drones.relZ[place] - targetZ) * kept;
            drones.prevX[place] = drones.x[place];
            drones.prevZ[place] = drones.z[place];
            drones.x[place] = tank.x + drones.relX[place];
            drones.z[place] = tank.z + drones.relZ[place];
        }
    }
}
