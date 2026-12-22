package io.tanio.gameserver.sim;

import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Protocol;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;

/**
 * Step 2 of the tick: the input of every player's tank from its buffer (game-protocol.md §8.1), idle time (rule 7) and the end
 * of the spawn protection by moving or firing. Bots get their input from their brain (step 2c).
 */
public final class InputSystem {

    /** 60 s without a change of move, aim or fire: idle, the time doesn't count. */
    public static final long IDLE_AFTER_TICKS = 60L * Protocol.TICK_RATE;

    private final World world;

    public InputSystem(World world) {
        this.world = world;
    }

    public void step() {
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (!tank.isBot()) {
                use(tank, tank.inputs.take());
            }
            if (!tank.alive) {
                continue;
            }
            if (tank.protectedNow && (tank.moveX != 0 || tank.moveZ != 0 || tank.firing)) {
                tank.protectedNow = false;
            }
            tank.idle = !tank.isBot() && world.tick - tank.lastActivityTick >= IDLE_AFTER_TICKS;
            if (tank.connected && !tank.idle) {
                tank.activeTicks++;
            }
        }
    }

    /** @param input null: stand still, don't fire, keep the aim */
    private void use(Tank tank, ClientMessage.Input input) {
        int moveX = input == null ? 0 : clampMove(input.getMoveX());
        int moveZ = input == null ? 0 : clampMove(input.getMoveZ());
        int aim = input == null ? tank.aim : input.getAim();
        boolean firing = input != null && input.fires();
        boolean changed = moveX != tank.moveX || moveZ != tank.moveZ || aim != tank.aim || firing != tank.firing;
        if (input != null && changed) { // idle: move, aim and fire didn't change (game-protocol.md §8.1)
            tank.lastActivityTick = world.tick;
        }
        tank.moveX = moveX;
        tank.moveZ = moveZ;
        tank.aim = aim;
        tank.firing = firing;
    }

    /** −128 is allowed on the wire; it counts as −127, so both directions have the same strength. */
    private static int clampMove(int value) {
        return Math.max(-127, value);
    }
}
