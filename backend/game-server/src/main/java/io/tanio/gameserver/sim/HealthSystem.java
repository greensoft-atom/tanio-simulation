package io.tanio.gameserver.sim;

import io.tanio.game.data.Stat;
import io.tanio.game.protocol.Protocol;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;

/** Step 8 of the tick: health comes back 5 s after the last damage; the spawn protection ends after 10 s (movement-and-physics.md §2). */
public final class HealthSystem {

    private final World world;
    private final long regenDelayTicks;

    public HealthSystem(World world) {
        this.world = world;
        this.regenDelayTicks = Math.round(world.battle.getTank().getRegenDelaySeconds() * Protocol.TICK_RATE);
    }

    public void step() {
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (!tank.alive) {
                continue;
            }
            if (tank.protectedNow && world.tick >= tank.protectionEndTick) {
                tank.protectedNow = false;
            }
            if (tank.health < tank.maxHealth && world.tick - tank.lastDamageTick >= regenDelayTicks) {
                double perSecond = tank.maxHealth * tank.stat(Stat.HEALTH_REGEN) / 100;
                tank.health = Math.min(tank.maxHealth, tank.health + perSecond * World.TICK);
            }
        }
    }
}
