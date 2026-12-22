package io.tanio.gameserver.sim;

import io.tanio.game.data.BattleRules;
import io.tanio.game.data.Buff;
import io.tanio.game.data.GameData;
import io.tanio.game.data.Stat;
import io.tanio.game.data.TankClass;
import io.tanio.gameserver.world.Tank;

/**
 * The stat formula (tank-classes.md §8, rule 2):
 * <pre>
 *   ((base + points × perPoint + healthPerLevel × (level − 1) for Max Health) × (1 + bonus% / 100)) × (1 + buff)
 * </pre>
 * and what follows from the stats: size, speed limit and penetration in fights against bullets.
 */
public final class TankStats {

    private final GameData data;
    private final BattleRules battle;

    public TankStats(GameData data) {
        this.data = data;
        this.battle = data.getBattle();
    }

    /** One stat of a tank with these choices; the buff may be null. */
    public double value(Stat stat, TankClass tankClass, int level, int points, double bonusPct, Buff buff) {
        return withoutBuff(stat, tankClass, level, points, bonusPct) * (1 + (buff == null ? 0 : buff.getBonus().get(stat)));
    }

    /**
     * Computes all stats of the tank again after a change of level, points, class or buff. Health rises by what max health
     * rose, and never stays above max health.
     */
    public void update(Tank tank) {
        Buff buff = tank.buff == Tank.NO_BUFF ? null : data.buff(tank.buff).orElse(null);
        for (Stat stat : Stat.values()) {
            tank.stats[stat.ordinal()] = value(stat, tank.tankClass, tank.level, tank.points[stat.ordinal()],
                    tank.profile.bonusPct(stat), buff);
        }
        if (tank.camouflaged) {
            tank.stats[Stat.MOVEMENT_SPEED.ordinal()] *= battle.getEquipment().getCamouflageSpeedFactor();
        }
        double buffPenetration = buff == null ? 0 : buff.getBonus().get(Stat.PENETRATION);
        tank.penetrationFight = withoutBuff(Stat.PENETRATION, tank.tankClass, tank.level, tank.points[Stat.PENETRATION.ordinal()], 0)
                * (1 + buffPenetration);
        double moveWithoutBuff = withoutBuff(Stat.MOVEMENT_SPEED, tank.tankClass, tank.level,
                tank.points[Stat.MOVEMENT_SPEED.ordinal()], tank.profile.bonusPct(Stat.MOVEMENT_SPEED));
        tank.speedLimit = battle.getMovement().getSpeedLimitFactor() * (moveWithoutBuff + tank.tankClass.getRecoil());
        tank.scale = battle.getTank().scale(tank.level);
        tank.radius = battle.getTank().getRadius() * tank.scale;
        double oldMax = tank.maxHealth;
        tank.maxHealth = tank.stat(Stat.MAX_HEALTH);
        if (tank.maxHealth > oldMax) {
            tank.health += tank.maxHealth - oldMax;
        }
        tank.health = Math.min(tank.health, tank.maxHealth);
        tank.statsVersion++;
    }

    private double withoutBuff(Stat stat, TankClass tankClass, int level, int points, double bonusPct) {
        double value = tankClass.getBase().get(stat) + points * tankClass.getPerPoint().get(stat);
        if (stat == Stat.MAX_HEALTH) {
            value += battle.getTank().getHealthPerLevel() * (level - 1);
        }
        return value * (1 + bonusPct / 100);
    }
}
