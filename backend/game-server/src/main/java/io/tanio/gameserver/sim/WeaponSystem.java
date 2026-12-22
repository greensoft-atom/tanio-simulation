package io.tanio.gameserver.sim;

import io.tanio.game.data.Barrel;
import io.tanio.game.data.BattleRules;
import io.tanio.game.data.Cannon;
import io.tanio.game.data.Stat;
import io.tanio.game.data.TankClass;
import io.tanio.game.protocol.Values;
import io.tanio.gameserver.world.Bullets;
import io.tanio.gameserver.world.DroneSwarm;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import io.tanio.gameserver.world.WorldEvents;
import java.util.List;

/**
 * Step 3 of the tick: volleys and drones (tank-classes.md §4, §6, §8).
 *
 * <p><b>Fire clock</b> (D87): the seconds collected toward the next volley. A firing tank fires when the clock has a whole
 * reload period, and keeps what is left over, so the rate is exactly the Reload stat. While it doesn't fire, the clock stops at
 * one period, so the first shot comes at once.
 *
 * <p><b>A volley</b> starts at the tank's place before this tick's movement. Origin, aim and speed are rounded to their wire
 * values first (game-protocol.md §3.4), so the client flies the same bullets from the {@code Volley}. Each barrel pushes the
 * tank back by recoil / barrels, opposite to its own direction (rule 10).
 *
 * <p><b>Drones</b> come one by one, one per reload period, after a new life and a class choice; a destroyed one comes back at
 * its place on the ring one period later.
 */
public final class WeaponSystem {

    /**
     * Sums of 0.05 aren't exact in binary (ten of them are 0.49999…), so the clock compares with this tolerance; otherwise a
     * reload period of exactly 0.5 s would fire one tick late. The client uses the same value.
     */
    static final double CLOCK_TOLERANCE = 1e-9;

    private final World world;
    private final BattleRules battle;

    public WeaponSystem(World world) {
        this.world = world;
        this.battle = world.battle;
    }

    public void step() {
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (!tank.alive) {
                continue;
            }
            if (tank.tankClass.getCannon() == Cannon.DRONES) {
                drones(tank);
            } else {
                bullets(tank);
            }
        }
    }

    private void bullets(Tank tank) {
        double period = tank.reloadPeriod();
        if (tank.firing) {
            if (tank.fireClock >= period - CLOCK_TOLERANCE) {
                fire(tank);
                tank.fireClock -= period;
            }
            tank.fireClock += World.TICK;
        } else {
            tank.fireClock = Math.min(tank.fireClock + World.TICK, period);
        }
    }

    /** One volley: a bullet from each barrel, in barrel order, with consecutive ids. */
    void fire(Tank tank) {
        TankClass tankClass = tank.tankClass;
        List<Barrel> barrels = tankClass.getBarrels();
        int x16 = Values.pos(tank.x);
        int z16 = Values.pos(tank.z);
        int aim16 = tank.aim;
        int speed16 = Values.speed16(Math.max(0, Math.min(255, tank.stat(Stat.BULLET_SPEED))));
        double originX = Values.posToUnits(x16);
        double originZ = Values.posToUnits(z16);
        double aim = Values.ang16ToRadians(aim16);
        double speed = Values.speed16ToUnits(speed16);
        double range = battle.getBullets().getRange() * tankClass.getViewFactor();
        double push = tankClass.getRecoil() / barrels.size();
        double rightX = Math.cos(aim);
        double rightZ = -Math.sin(aim);
        double aheadX = Math.sin(aim);
        double aheadZ = Math.cos(aim);
        int firstId = world.takeBulletIds(barrels.size());
        Bullets bullets = world.bullets;
        for (int b = 0; b < barrels.size(); b++) {
            Barrel barrel = barrels.get(b);
            double angle = aim + Math.toRadians(barrel.getAngle());
            int slot = bullets.add();
            bullets.serial[slot] = world.nextSerial();
            bullets.id[slot] = (firstId + b) & 0xFFFF;
            bullets.ownerId[slot] = tank.id;
            bullets.ownerLife[slot] = tank.life;
            bullets.startTick[slot] = world.tick;
            bullets.startX[slot] = originX + (barrel.getX() * rightX + barrel.getZ() * aheadX) * tank.scale;
            bullets.startZ[slot] = originZ + (barrel.getX() * rightZ + barrel.getZ() * aheadZ) * tank.scale;
            bullets.dirX[slot] = Motion.dirX(angle);
            bullets.dirZ[slot] = Motion.dirZ(angle);
            bullets.speed[slot] = speed;
            bullets.radius[slot] = battle.getBullets().getRadiusPerSize() * barrel.getSize() * tank.scale;
            bullets.range[slot] = range;
            bullets.damage[slot] = tank.stat(Stat.BULLET_DAMAGE);
            bullets.penetration[slot] = tank.stat(Stat.PENETRATION);
            bullets.penetrationFight[slot] = tank.penetrationFight;
            bullets.prevX[slot] = bullets.startX[slot];
            bullets.prevZ[slot] = bullets.startZ[slot];
            bullets.x[slot] = bullets.startX[slot];
            bullets.z[slot] = bullets.startZ[slot];
            tank.vx -= push * bullets.dirX[slot];
            tank.vz -= push * bullets.dirZ[slot];
        }
        WorldEvents events = world.events;
        events.volleyTank.add(tank.id);
        events.volleyClass.add(tankClass.getIndex());
        events.volleyLevel.add(tank.level);
        events.volleyFirstBullet.add(firstId);
        events.volleyX.add(x16);
        events.volleyZ.add(z16);
        events.volleyAim.add(aim16);
        events.volleySpeed.add(speed16);
        events.volleySeq.add(tank.inputs.ackSeq());
        events.volleyRange.add((int) Math.ceil(range));
    }

    private void drones(Tank tank) {
        DroneSwarm drones = tank.drones;
        double period = tank.reloadPeriod();
        for (int place = 0; place < drones.places; place++) {
            if ((drones.awayMask & 1 << place) != 0) {
                drones.comeBackIn[place] -= World.TICK;
                if (drones.comeBackIn[place] <= CLOCK_TOLERANCE) {
                    appear(tank, place);
                }
            }
        }
        int next = drones.nextNewPlace();
        if (next < 0) {
            tank.fireClock = Math.min(tank.fireClock + World.TICK, period);
            return;
        }
        tank.fireClock += World.TICK;
        if (tank.fireClock >= period - CLOCK_TOLERANCE) {
            appear(tank, next);
            tank.fireClock -= period;
        }
    }

    /** A drone appears at its place on the ring with a fresh penetration (D89). */
    private void appear(Tank tank, int place) {
        DroneSwarm drones = tank.drones;
        drones.aliveMask |= 1 << place;
        drones.awayMask &= ~(1 << place);
        drones.serial[place] = world.nextSerial();
        drones.penetration[place] = tank.stat(Stat.PENETRATION);
        drones.penetrationFight[place] = tank.penetrationFight;
        drones.used[place] = 0;
        double angle = ringAngle(place, drones.places);
        double ringRadius = battle.getDrones().getRingRadius() * tank.scale * tank.scale;
        drones.relX[place] = Motion.dirX(angle) * ringRadius;
        drones.relZ[place] = Motion.dirZ(angle) * ringRadius;
        drones.x[place] = tank.x + drones.relX[place];
        drones.z[place] = tank.z + drones.relZ[place];
        drones.prevX[place] = drones.x[place];
        drones.prevZ[place] = drones.z[place];
    }

    /** Place i of n on the ring is in the direction of the angle i × 360° / n, clockwise from up (rule 12). */
    static double ringAngle(int place, int places) {
        return 2 * Math.PI * place / places;
    }
}
