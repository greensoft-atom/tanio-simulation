package io.tanio.gameserver.sim;

import io.tanio.game.data.BattleRules.EquipmentRules;
import io.tanio.game.data.Levels;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.Values;
import io.tanio.gameserver.mode.GameMode;
import io.tanio.gameserver.world.Mines;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.Collections;
import java.util.List;

/**
 * Equipment in battle (economy-and-shop.md §4.1, D143, D152): the uses of the ticket, the effects, the mines, and who sees a
 * camouflaged tank or a mine.
 *
 * <p>{@link #use} runs for a UseItem command, before the tick's systems. {@link #step} runs after the damage: an armed mine
 * explodes when an enemy touches it, and ends after its time; a camouflage ends after its time or when the tank fires, deals or
 * takes damage or takes a gem ({@link DamageSystem} moves its end to this tick), a blast included. A mine ends at once when its
 * owner leaves the room ({@link World#removeTank}). Bases are safe zones (game-modes.md §6): no mine is dropped inside one, and a
 * tank inside one neither triggers a mine nor takes a blast. A dominator (game-modes.md §8) is a part of the map: it neither triggers
 * a mine nor takes a blast, so mines can't take it.
 */
public final class ItemSystem {

    private final World world;
    private final GameMode mode;
    private final TankStats stats;
    private final DamageSystem damage;
    private final EquipmentRules rules;
    private final Levels levels;
    private final double scopeRange2;
    private final List<ModeRules.Base> bases;

    public ItemSystem(World world, GameMode mode, TankStats stats, DamageSystem damage) {
        this.world = world;
        this.mode = mode;
        this.stats = stats;
        this.damage = damage;
        this.rules = world.battle.getEquipment();
        this.levels = world.battle.getLevels();
        this.scopeRange2 = rules.getScopeRange() * rules.getScopeRange();
        this.bases = world.rules.hasTeams() ? world.rules.getTeams().safeBases() : Collections.<ModeRules.Base>emptyList();
    }

    /**
     * UseItem: one use of a piece of equipment, if the tank is alive, has a use left, the cooldown is over and the item's own rule
     * allows it. Otherwise nothing happens; the client learns the state from SelfState.
     *
     * @return whether it was used
     */
    public boolean use(Tank tank, int item) {
        if (item <= 0 || item >= Tank.ITEM_SLOTS || !tank.alive || tank.itemsLeft[item] <= 0 || world.tick < tank.itemReadyTick[item]
                || blocked(tank, item)) {
            return false;
        }
        EquipmentRules.Item rule = rules.item(item);
        switch (item) {
            case Codes.ITEM_LEVEL_UP:
                // the exp of the new level: ProgressionSystem gives the levels and their skill points in this tick
                int level = Math.min(rules.getLevelUpMaxLevel(), tank.level + rules.getLevelUpLevels());
                tank.exp = Math.max(tank.exp, levels.totalExp(level));
                tank.levelUpUsedInLife = true;
                break;
            case Codes.ITEM_MINE:
                long arm = world.tick + ticks(rules.getMineArmSeconds());
                if (world.mines.add(tank, tank.x, tank.z, arm, world.tick + ticks(rule.getSeconds())) < 0) {
                    return false;
                }
                break;
            case Codes.ITEM_CAMOUFLAGE:
                tank.camouflaged = true;
                tank.camouflageEndTick = world.tick + ticks(rule.getSeconds());
                stats.update(tank);
                break;
            default: // Codes.ITEM_SCOPE
                tank.scopeEndTick = world.tick + ticks(rule.getSeconds());
                break;
        }
        tank.itemsLeft[item]--;
        tank.itemsUsed[item]++;
        tank.itemReadyTick[item] = world.tick + ticks(rule.getCooldownSeconds());
        return true;
    }

    /**
     * Not usable now for another reason than the cooldown: the warm-up of a guild match; Level Up used in this life or at its level
     * cap; all mines out, or the tank stands in a base.
     */
    public boolean blocked(Tank tank, int item) {
        if (world.peaceful) {
            return true; // the warm-up of a guild match: everything waits for the match (D174)
        }
        if (item == Codes.ITEM_LEVEL_UP) {
            return tank.levelUpUsedInLife || tank.level >= rules.getLevelUpMaxLevel();
        }
        return item == Codes.ITEM_MINE && (world.mines.countOf(tank) >= rules.getMineMaxActive() || inBase(tank));
    }

    /** Mines first: a blast ends the camouflage of its victims in the same tick. */
    public void step() {
        mines();
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (tank.camouflaged && (world.tick >= tank.camouflageEndTick || tank.firing || !tank.alive)) {
                endCamouflage(tank);
            }
        }
    }

    private void endCamouflage(Tank tank) {
        tank.camouflaged = false;
        tank.camouflageEndTick = world.tick;
        stats.update(tank);
    }

    private void mines() {
        Mines mines = world.mines;
        for (int slot = mines.size() - 1; slot >= 0; slot--) {
            Tank owner = mines.owner[slot];
            if (world.tick >= mines.endTick[slot] || world.tank(owner.id) != owner) { // the second: a safety net, see removeTank
                mines.remove(slot);
            } else if (world.tick >= mines.armTick[slot] && touchedByEnemy(slot)) {
                explode(slot);
                mines.remove(slot);
            }
        }
    }

    private boolean touchedByEnemy(int slot) {
        Mines mines = world.mines;
        Tank owner = mines.owner[slot];
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            double reach = tank.radius + rules.getMineRadius();
            if (tank.alive && !tank.protectedNow && !tank.dominator && mode.enemies(owner.id, tank.id) && !inBase(tank)
                    && distance2(tank, mines.x[slot], mines.z[slot]) <= reach * reach) {
                return true;
            }
        }
        return false;
    }

    /** Every enemy of the owner whose body is within the blast loses a share of its max health; a kill is the owner's. */
    private void explode(int slot) {
        Mines mines = world.mines;
        Tank owner = mines.owner[slot];
        boolean credited = owner.alive && owner.life == mines.ownerLife[slot];
        world.events.blastOwner.add(owner.id);
        world.events.blastX.add(Values.pos(mines.x[slot]));
        world.events.blastZ.add(Values.pos(mines.z[slot]));
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            double reach = tank.radius + rules.getMineBlastRadius();
            if (!tank.alive || tank.protectedNow || tank.dominator || !mode.enemies(owner.id, tank.id) || inBase(tank)
                    || distance2(tank, mines.x[slot], mines.z[slot]) > reach * reach) {
                continue;
            }
            damage.damage(tank, tank.maxHealth * rules.getMineBlastShare(), true);
            if (tank.health <= 0) {
                damage.kill(tank, Codes.KILLER_MINE, owner, credited);
            }
        }
    }

    /**
     * Whether `viewer` may get `tank` at all: not camouflaged, a teammate, or an enemy within the range of the viewer's scope. The
     * view box comes on top.
     */
    public boolean sees(Tank viewer, Tank tank) {
        return !tank.camouflaged || !mode.enemies(viewer.id, tank.id) || scopeReaches(viewer, tank.x, tank.z);
    }

    /** Whether `viewer` may get the mine: its own, a teammate's, or an enemy's within the range of the viewer's scope. */
    public boolean seesMine(Tank viewer, int slot) {
        Mines mines = world.mines;
        Tank owner = mines.owner[slot];
        return owner == viewer || !mode.enemies(viewer.id, owner.id) || scopeReaches(viewer, mines.x[slot], mines.z[slot]);
    }

    private boolean scopeReaches(Tank viewer, double x, double z) {
        return viewer.alive && world.tick < viewer.scopeEndTick && distance2(viewer, x, z) <= scopeRange2;
    }

    private boolean inBase(Tank tank) {
        for (int i = 0; i < bases.size(); i++) {
            if (bases.get(i).contains(tank.x, tank.z)) {
                return true;
            }
        }
        return false;
    }

    private static double distance2(Tank tank, double x, double z) {
        double dx = tank.x - x;
        double dz = tank.z - z;
        return dx * dx + dz * dz;
    }

    private static long ticks(double seconds) {
        return Math.round(seconds * Protocol.TICK_RATE);
    }
}
