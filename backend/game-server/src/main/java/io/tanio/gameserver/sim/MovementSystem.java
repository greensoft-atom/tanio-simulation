package io.tanio.gameserver.sim;

import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;

/** Step 4 of the tick: every living tank moves by rule 1 ({@link Motion#moveTank}). */
public final class MovementSystem {

    private final World world;
    private final Motion motion;

    public MovementSystem(World world, Motion motion) {
        this.world = world;
        this.motion = motion;
    }

    public void step() {
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            tank.prevX = tank.x;
            tank.prevZ = tank.z;
            if (tank.dominator) {
                tank.vx = 0;
                tank.vz = 0;
            } else if (tank.alive) {
                motion.moveTank(tank);
            }
        }
    }
}
