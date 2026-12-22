package io.tanio.game.data;

import java.util.List;
import lombok.Value;

/**
 * The rules of a battle for every mode: gamedata/battle.json. Sources: progression.md §2, movement-and-physics.md and
 * tank-classes.md. Distances are in units (u), times in seconds, speeds in u/s, pushes in u/s added to the velocity.
 */
@Value
public class BattleRules {

    static final String FILE = "battle.json";

    Levels levels;
    TankRules tank;
    MovementRules movement;
    BulletRules bullets;
    ContactRules contact;
    ExpRules exp;
    DroneRules drones;
    GemRules gem;

    @Value
    public static class TankRules {
        /** Hit radius at scale 1 (level 47 and higher). */
        double radius;
        double scaleAtLevel1;
        double scalePerLevel;
        double maxScale;
        /** Max health added per battle level above 1. */
        double healthPerLevel;
        /** Spawn protection: no damage and no pushes, until the tank moves or fires. */
        double protectionSeconds;
        /** Health comes back only this long after the last damage. */
        double regenDelaySeconds;

        /** The size of a tank of this level: everything of the tank (radius, barrels, bullets) grows with it. */
        public double scale(int level) {
            return Math.min(maxScale, scaleAtLevel1 + scalePerLevel * (level - 1));
        }
    }

    /** movement-and-physics.md §10, rule 1. */
    @Value
    public static class MovementRules {
        /** Top speed = this × the Movement Speed stat (Simple: 11 u/s). */
        double topSpeedPerMove;
        /** The client keeps this share of the difference to the target velocity per physics step of dragStepSeconds. */
        double dragFactor;
        double dragStepSeconds;
        /** Speed limit = this × (Movement Speed without buff + recoil). */
        double speedLimitFactor;

        /** The share of the difference to the target velocity that is left after this time (0.899 for a tick of 0.05 s). */
        public double keptAfter(double seconds) {
            return Math.pow(dragFactor, seconds / dragStepSeconds);
        }
    }

    /** movement-and-physics.md §3, tank-classes.md §5. */
    @Value
    public static class BulletRules {
        double lifetimeSeconds;
        /** The bullet ends after this distance × the view factor of the shooter's class (D62). */
        double range;
        /** A bullet starts this much faster than its speed stat … */
        double extraStartSpeed;
        /** … and slows down by this many u/s per second until it has its speed stat. */
        double slowDown;
        /** Bullet radius = this × barrel size × tank scale. */
        double radiusPerSize;
        /** Push of a target that is hit. */
        double push;
        /** Penetration used by hitting a tank, and a shape. */
        double costTank;
        double costShape;

        /** The distance a bullet with this speed stat has flown after t seconds (movement-and-physics.md §3). */
        public double distance(double speed, double t) {
            double slowing = extraStartSpeed / slowDown;
            if (t <= slowing) {
                return (speed + extraStartSpeed) * t - slowDown / 2 * t * t;
            }
            return speed * t + extraStartSpeed * slowing / 2;
        }
    }

    @Value
    public static class ContactRules {
        /** Push of two tanks that touch; each loses the other's Body Damage. */
        double ramPush;
        /** A tank that touches a shape loses this much health and is pushed. */
        double shapeDamage;
        double shapePush;
    }

    /** Battle exp for a kill: killShare × (victim's exp + killBonus); for a bot also × botKillShare. */
    @Value
    public static class ExpRules {
        double killShare;
        double killBonus;
        double botKillShare;
    }

    /** movement-and-physics.md §10, rule 12, and tank-classes.md §6. Distances grow with the owner's scale. */
    @Value
    public static class DroneRules {
        /** Radius of the ring of idle drones, × scale². */
        double ringRadius;
        /** Distance of the target point ahead while firing, × scale. */
        double reach;
        /** Firing drones wait at the target point + offsetScale × scale × offsets[place]. */
        double offsetScale;
        /** Per second, a drone covers approach × Bullet Speed of the rest of its way (as a rate, e^(−approach × speed × t)). */
        double approach;
        double push;
        /** Hit shapes at scale 1. */
        double triangleRadius;
        double squareSide;
        /** One fixed offset per place on the ring, the same on server and client (tank-classes.md §8, rule 11). */
        List<Point> offsets;
    }

    @Value
    public static class GemRules {
        /** Side of the square that collects the gem. */
        double size;
    }

    void check(Problems problems) {
        String file = FILE;
        problems.check(levels != null && tank != null && movement != null && bullets != null && contact != null && exp != null
                && drones != null && gem != null, file, "levels, tank, movement, bullets, contact, exp, drones and gem are needed");
        if (!isComplete()) {
            return;
        }
        levels.check(file, problems);
        problems.check(tank.radius > 0 && tank.scaleAtLevel1 > 0 && tank.scalePerLevel >= 0 && tank.maxScale >= tank.scaleAtLevel1
                && tank.healthPerLevel >= 0 && tank.protectionSeconds >= 0 && tank.regenDelaySeconds >= 0, file,
                "tank: a size more than 0, maxScale ≥ scaleAtLevel1, nothing negative");
        problems.check(movement.topSpeedPerMove > 0 && movement.dragFactor > 0 && movement.dragFactor < 1 && movement.dragStepSeconds > 0
                && movement.speedLimitFactor > 0, file, "movement: dragFactor between 0 and 1, the other values more than 0");
        problems.check(bullets.lifetimeSeconds > 0 && bullets.range > 0 && bullets.extraStartSpeed >= 0 && bullets.slowDown > 0
                && bullets.radiusPerSize > 0 && bullets.push >= 0 && bullets.costTank > 0 && bullets.costShape > 0, file,
                "bullets: values more than 0 (extraStartSpeed and push may be 0)");
        problems.check(contact.ramPush >= 0 && contact.shapeDamage >= 0 && contact.shapePush >= 0, file, "contact: nothing negative");
        problems.check(exp.killShare >= 0 && exp.killShare <= 1 && exp.botKillShare >= 0 && exp.botKillShare <= 1 && exp.killBonus >= 0,
                file, "exp: the shares are 0 to 1, the bonus isn't negative");
        problems.check(drones.ringRadius > 0 && drones.reach > 0 && drones.offsetScale >= 0 && drones.approach > 0 && drones.push >= 0
                && drones.triangleRadius > 0 && drones.squareSide > 0 && drones.offsets != null, file, "drones: sizes more than 0");
        if (drones.offsets != null) {
            for (Point offset : drones.offsets) {
                problems.check(Math.abs(offset.getX()) <= 1 && Math.abs(offset.getZ()) <= 1, file, "drones.offsets: x and z are −1 to 1");
            }
        }
        problems.check(gem.size > 0, file, "gem.size must be more than 0");
    }

    private boolean isComplete() {
        return levels != null && tank != null && movement != null && bullets != null && contact != null && exp != null && drones != null
                && gem != null;
    }
}
