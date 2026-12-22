package io.tanio.gameserver.sim;

import io.tanio.game.data.Buff;
import io.tanio.game.data.Cannon;
import io.tanio.game.data.Levels;
import io.tanio.game.data.Stat;
import io.tanio.game.data.TankClass;
import io.tanio.game.data.TankClasses;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.List;
import java.util.Optional;

/**
 * Step 9 of the tick and the choices of a player (progression.md §2, tank-classes.md §8 rule 1): exp → battle level and skill
 * points; Max Health and size grow with the level. A choice that isn't allowed at this moment is ignored; the client learns the
 * real state from SelfState (game-protocol.md §4).
 */
public final class ProgressionSystem {

    private final World world;
    private final TankStats stats;
    private final Lives lives;
    private final Levels levels;
    private final TankClasses classes;

    public ProgressionSystem(World world, TankStats stats, Lives lives) {
        this.world = world;
        this.stats = stats;
        this.lives = lives;
        this.levels = world.battle.getLevels();
        this.classes = world.data.getClasses();
    }

    public void step() {
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (tank.alive) {
                levelUp(tank);
            }
        }
    }

    private void levelUp(Tank tank) {
        int level = levels.levelFor(tank.exp);
        if (level <= tank.level) {
            return;
        }
        tank.unspent += levels.skillPointsAt(level) - levels.skillPointsAt(tank.level);
        tank.level = level;
        tank.maxLevel = Math.max(tank.maxLevel, level);
        stats.update(tank);
    }

    /** AddStat: up to `count` points, as many as are free and fit under the limit per stat. */
    public boolean addStat(Tank tank, int statId, int count) {
        if (!tank.alive || statId < 0 || statId >= Stat.values().length || count < 1) {
            return false;
        }
        int points = Math.min(count, Math.min(tank.unspent, levels.getMaxPointsPerStat() - tank.points[statId]));
        if (points <= 0) {
            return false;
        }
        tank.points[statId] += points;
        tank.unspent -= points;
        stats.update(tank);
        return true;
    }

    /** ChooseClass: a child of the current class, its level reached, unlocked on the account. The points stay. */
    public boolean chooseClass(Tank tank, int classId) {
        Optional<TankClass> chosen = classes.ofIndex(classId);
        if (!tank.alive || !chosen.isPresent() || !canChoose(tank, chosen.get())) {
            return false;
        }
        boolean hadDrones = tank.tankClass.getCannon() == Cannon.DRONES;
        tank.tankClass = chosen.get();
        stats.update(tank);
        if (hadDrones || tank.tankClass.getCannon() == Cannon.DRONES) {
            lives.resetDrones(tank);
        } else {
            tank.fireClock = Math.min(tank.fireClock, tank.reloadPeriod());
        }
        return true;
    }

    /** ChooseBuff: once per life, from the buff level on. */
    public boolean chooseBuff(Tank tank, int buffId) {
        Optional<Buff> buff = world.data.buff(buffId);
        if (!tank.alive || !buff.isPresent() || tank.buff != Tank.NO_BUFF || tank.level < levels.getBuffLevel()) {
            return false;
        }
        tank.buff = buffId;
        stats.update(tank);
        return true;
    }

    public boolean canChooseBuff(Tank tank) {
        return tank.alive && tank.buff == Tank.NO_BUFF && tank.level >= levels.getBuffLevel();
    }

    /** Bit n = the class with index n may be chosen now: SelfState.classChoice. */
    public long classChoices(Tank tank) {
        if (!tank.alive) {
            return 0;
        }
        long mask = 0;
        List<TankClass> children = classes.children(tank.tankClass);
        for (TankClass child : children) {
            if (canChoose(tank, child)) {
                mask |= 1L << child.getIndex();
            }
        }
        return mask;
    }

    private boolean canChoose(Tank tank, TankClass chosen) {
        return tank.tankClass.getId().equals(chosen.getParent()) && tank.level >= levels.classChoiceLevel(chosen.getTier())
                && tank.profile.hasClass(chosen.getIndex());
    }
}
