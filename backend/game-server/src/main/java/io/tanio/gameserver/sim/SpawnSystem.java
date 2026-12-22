package io.tanio.gameserver.sim;

import io.tanio.game.data.ModeRules;
import io.tanio.game.data.ShapeType;
import io.tanio.gameserver.world.Gems;
import io.tanio.gameserver.world.Shapes;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.List;

/**
 * Step 10 of the tick and the free places (realtime-and-rooms.md §3): shapes come back at once, gems 10–20 s after they were
 * taken, each at a random place away from other things and from tanks. Tanks spawn where no fight is. Bots: step 2c.
 */
public final class SpawnSystem {

    /** Tries for a shape or gem; then it's put at the last place tried (the map has room for far more). */
    private static final int THING_TRIES = 30;

    private final World world;
    private final ModeRules rules;
    private final double gemHalf;

    public SpawnSystem(World world) {
        this.world = world;
        this.rules = world.rules;
        this.gemHalf = world.battle.getGem().getSize() / 2;
    }

    /** A new room: every shape and gem at its place. The shares of the types are exact: 240 cubes, 100 pyramids, 60 icospheres. */
    public void fillNewWorld() {
        List<ShapeType> types = world.data.getShapes();
        Shapes shapes = world.shapes;
        int slot = 0;
        for (int t = 0; t < types.size(); t++) {
            int count = t == types.size() - 1 ? shapes.count() - slot : (int) Math.round(types.get(t).getShare() * shapes.count());
            for (int i = 0; i < count && slot < shapes.count(); i++) {
                shapes.type[slot] = types.get(t);
                placeShape(slot);
                slot++;
            }
        }
        for (int gem = 0; gem < world.gems.count(); gem++) {
            placeGem(gem);
        }
    }

    public void step() {
        Shapes shapes = world.shapes;
        for (int slot = 0; slot < shapes.count(); slot++) {
            if (!shapes.isThere(slot)) {
                placeShape(slot);
            }
        }
        Gems gems = world.gems;
        for (int gem = 0; gem < gems.count(); gem++) {
            if (!gems.isThere(gem) && world.tick >= gems.backAtTick[gem]) {
                placeGem(gem);
            }
        }
    }

    /** The tick when a gem taken now comes back. */
    public long gemBackTick() {
        double seconds = rules.getGemRespawnSeconds().getMin()
                + world.random.nextDouble() * (rules.getGemRespawnSeconds().getMax() - rules.getGemRespawnSeconds().getMin());
        return world.tick + Math.max(1, Math.round(seconds / World.TICK));
    }

    /**
     * A place for a tank of this radius: no shape or gem within freeDistance and no tank within tankDistance; after `tries`
     * tries the tank distance becomes tankDistanceLater, and after twice as many tries only shapes and gems count.
     *
     * @return {x, z}
     */
    public double[] tankPlace(double radius) {
        ModeRules.TankSpawn spawn = rules.getTankSpawn();
        double limit = rules.getTankBorder() - spawn.getFreeDistance();
        double x = 0;
        double z = 0;
        for (int attempt = 0; attempt < 3 * spawn.getTries(); attempt++) {
            x = randomIn(limit);
            z = randomIn(limit);
            double tankDistance = attempt < spawn.getTries() ? spawn.getTankDistance()
                    : attempt < 2 * spawn.getTries() ? spawn.getTankDistanceLater() : 0;
            if (isFreeOfThings(x, z, radius + spawn.getFreeDistance(), -1, -1) && isFreeOfTanks(x, z, tankDistance)) {
                break;
            }
        }
        return new double[] {x, z};
    }

    private void placeShape(int slot) {
        Shapes shapes = world.shapes;
        double half = shapes.type[slot].getSize() / 2;
        double limit = rules.getMapHalfSize() - half;
        double x = 0;
        double z = 0;
        for (int attempt = 0; attempt < THING_TRIES; attempt++) {
            x = randomIn(limit);
            z = randomIn(limit);
            if (isFreeOfThings(x, z, half + rules.getShapeFreeDistance(), slot, -1)
                    && isFreeOfTanks(x, z, rules.getShapeTankDistance())) {
                break;
            }
        }
        shapes.x[slot] = x;
        shapes.z[slot] = z;
        shapes.health[slot] = shapes.type[slot].getHealth();
        shapes.serial[slot] = world.nextSerial();
        world.staticGridChanged = true;
    }

    private void placeGem(int gem) {
        Gems gems = world.gems;
        double limit = rules.getMapHalfSize() - gemHalf;
        double x = 0;
        double z = 0;
        for (int attempt = 0; attempt < THING_TRIES; attempt++) {
            x = randomIn(limit);
            z = randomIn(limit);
            if (isFreeOfThings(x, z, gemHalf + rules.getShapeFreeDistance(), -1, gem)
                    && isFreeOfTanks(x, z, rules.getShapeTankDistance())) {
                break;
            }
        }
        gems.x[gem] = x;
        gems.z[gem] = z;
        gems.serial[gem] = world.nextSerial();
        world.staticGridChanged = true;
    }

    /** Whether no shape or gem (other than the one being placed) is nearer than `distance` + its own half size. */
    private boolean isFreeOfThings(double x, double z, double distance, int ownShape, int ownGem) {
        Shapes shapes = world.shapes;
        for (int s = 0; s < shapes.count(); s++) {
            if (s != ownShape && shapes.isThere(s) && near(x, z, shapes.x[s], shapes.z[s], distance + shapes.halfSize(s))) {
                return false;
            }
        }
        Gems gems = world.gems;
        for (int g = 0; g < gems.count(); g++) {
            if (g != ownGem && gems.isThere(g) && near(x, z, gems.x[g], gems.z[g], distance + gemHalf)) {
                return false;
            }
        }
        return true;
    }

    private boolean isFreeOfTanks(double x, double z, double distance) {
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (tank.alive && near(x, z, tank.x, tank.z, distance)) {
                return false;
            }
        }
        return true;
    }

    private static boolean near(double x1, double z1, double x2, double z2, double distance) {
        double dx = x1 - x2;
        double dz = z1 - z2;
        return dx * dx + dz * dz < distance * distance;
    }

    private double randomIn(double limit) {
        return (world.random.nextDouble() * 2 - 1) * limit;
    }
}
