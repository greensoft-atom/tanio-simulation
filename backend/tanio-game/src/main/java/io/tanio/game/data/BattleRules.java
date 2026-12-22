package io.tanio.game.data;

import java.util.Arrays;
import java.util.Collections;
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
    EquipmentRules equipment;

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

    /** Equipment in battle (economy-and-shop.md §4.1, D143). The codes are those of item_def in player-service. */
    @Value
    public static class EquipmentRules {
        /** The items in id order: 1 Level Up, 2 Mine, 3 Camouflage Net, 4 Detection Scope (Codes.ITEM_*). */
        public static final List<String> CODES = Collections.unmodifiableList(Arrays.asList("LEVEL_UP", "MINE", "CAMO_NET", "SCOPE"));

        List<Item> items;
        /** Level Up: so many battle levels at once, not above maxLevel; once per life. */
        int levelUpLevels;
        int levelUpMaxLevel;
        /**
         * Mine: armed after armSeconds; explodes when an enemy tank touches its radius; every enemy within blastRadius loses
         * blastShare of its max health. At most maxActive per tank; it lies `seconds` of its item.
         */
        double mineArmSeconds;
        int mineMaxActive;
        double mineRadius;
        double mineBlastRadius;
        double mineBlastShare;
        /** Camouflage Net: Movement Speed × this while it lasts. */
        double camouflageSpeedFactor;
        /** Detection Scope: shows camouflaged enemies and enemy mines within this distance. */
        double scopeRange;

        /** @param id 1 to 4 */
        public Item item(int id) {
            return items.get(id - 1);
        }

        /** The item of a code of player-service, or null. */
        public Item byCode(String code) {
            int index = CODES.indexOf(code);
            return index < 0 ? null : items.get(index);
        }

        @Value
        public static class Item {
            int id;
            String code;
            /** The most uses in one visit of a room (the ticket carries min(owned, perMatch)), 1 to 255. */
            int perMatch;
            /** How long the effect lasts (a mine: how long it lies); 0 = at once. */
            double seconds;
            /** From a use until the next one may come. */
            double cooldownSeconds;
        }

        void check(String file, int maxLevel, Problems problems) {
            problems.check(items != null && items.size() == CODES.size(), file,
                    "equipment.items: the 4 items LEVEL_UP, MINE, CAMO_NET, SCOPE");
            if (items != null && items.size() == CODES.size()) {
                for (int i = 0; i < items.size(); i++) {
                    Item item = items.get(i);
                    problems.check(item.id == i + 1 && CODES.get(i).equals(item.code), file,
                            "equipment.items: item " + (i + 1) + " is " + CODES.get(i));
                    problems.check(item.perMatch >= 1 && item.perMatch <= 255 && item.seconds >= 0 && item.cooldownSeconds >= 0, file,
                            "equipment.items: perMatch 1 to 255, no negative time");
                }
                problems.check(items.get(1).seconds > 0 && items.get(2).seconds > 0 && items.get(3).seconds > 0, file,
                        "equipment.items: a mine, a camouflage and a scope last more than 0 s");
            }
            problems.check(levelUpLevels >= 1 && levelUpMaxLevel >= 1 && levelUpMaxLevel <= maxLevel, file,
                    "equipment: levelUpLevels at least 1, levelUpMaxLevel up to levels.max");
            problems.check(mineArmSeconds >= 0 && mineMaxActive >= 1 && mineRadius > 0 && mineBlastRadius >= mineRadius
                    && mineBlastShare > 0 && mineBlastShare <= 1, file,
                    "equipment: mine radius more than 0, blastRadius ≥ radius, blastShare in (0, 1], at least one mine");
            problems.check(camouflageSpeedFactor > 0 && camouflageSpeedFactor <= 1 && scopeRange > 0, file,
                    "equipment: camouflageSpeedFactor in (0, 1], scopeRange more than 0");
        }
    }

    void check(Problems problems) {
        String file = FILE;
        problems.check(isComplete(), file, "levels, tank, movement, bullets, contact, exp, drones, gem and equipment are needed");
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
        equipment.check(file, levels.getMax(), problems);
    }

    private boolean isComplete() {
        return levels != null && tank != null && movement != null && bullets != null && contact != null && exp != null && drones != null
                && gem != null && equipment != null;
    }
}
