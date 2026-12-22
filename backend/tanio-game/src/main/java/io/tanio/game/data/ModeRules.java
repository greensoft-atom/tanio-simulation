package io.tanio.game.data;

import lombok.Value;

/** The rules of one mode: gamedata/modes/(mode).json. FFA: realtime-and-rooms.md §3. */
@Value
public class ModeRules {

    Mode mode;
    /** The map goes from −mapHalfSize to +mapHalfSize in x and z. */
    double mapHalfSize;
    /** The centre of a tank stays inside ±tankBorder. */
    double tankBorder;
    /** Seats for humans; bots don't take seats. */
    int seats;
    /** The lobby places players only up to this number; the rest is for joining a friend. */
    int softCap;
    /** A dead player may start a new life in the same room. */
    boolean respawn;
    int shapes;
    /** A new shape keeps this distance to other things, and shapeTankDistance to tanks. */
    double shapeFreeDistance;
    double shapeTankDistance;
    int gems;
    Range gemRespawnSeconds;
    TankSpawn tankSpawn;
    Bots bots;

    /** A free place for a tank: no shape or gem within freeDistance, no tank within tankDistance (after `tries` tries: later). */
    @Value
    public static class TankSpawn {
        double freeDistance;
        double tankDistance;
        double tankDistanceLater;
        int tries;
    }

    /** Whether bots may fill rooms of this mode, and how often one joins. How many: the switch bots.fill-to of the lobby. */
    @Value
    public static class Bots {
        boolean allowed;
        Range joinSeconds;
    }

    void check(String file, Mode expected, Problems problems) {
        problems.check(mode == expected, file, "mode must be " + expected);
        problems.check(mapHalfSize > 0 && mapHalfSize <= 500 && tankBorder > 0 && tankBorder < mapHalfSize, file,
                "mapHalfSize up to 500 (positions are sent as ±511 u), tankBorder inside the map");
        problems.check(seats >= 1 && seats <= 200 && softCap >= 1 && softCap <= seats, file,
                "seats 1 to 200 (tank ids are one byte, with room for bots), softCap 1 to seats");
        problems.check(shapes >= 0 && shapes <= 65535 && gems >= 0 && gems <= 255, file,
                "at most 65,535 shapes and 255 gems (the size of their ids)");
        problems.check(shapeFreeDistance >= 0 && shapeTankDistance >= 0, file, "the shape distances can't be negative");
        problems.check(gemRespawnSeconds != null && gemRespawnSeconds.isValid(), file, "gemRespawnSeconds: 0 ≤ min ≤ max");
        problems.check(tankSpawn != null && tankSpawn.freeDistance >= 0 && tankSpawn.tankDistanceLater >= 0
                && tankSpawn.tankDistanceLater <= tankSpawn.tankDistance && tankSpawn.tries >= 1, file,
                "tankSpawn: tankDistanceLater ≤ tankDistance, at least one try");
        problems.check(bots != null && bots.joinSeconds != null && bots.joinSeconds.isValid(), file, "bots.joinSeconds: 0 ≤ min ≤ max");
    }
}
