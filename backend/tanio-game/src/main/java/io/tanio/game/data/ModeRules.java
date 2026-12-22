package io.tanio.game.data;

import java.util.List;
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
    /** Team modes (game-modes.md §6); null in modes without teams. */
    Teams teams;

    public boolean hasTeams() {
        return teams != null;
    }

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

    /** The teams of a team mode, with their bases. Team ids are 1, 2, … in the order of the bases (the ids of the protocol). */
    @Value
    public static class Teams {
        /** Seats of one team; the seats of the room are all teams together. */
        int seatsPerTeam;
        /** The lobby fills a team only up to this; the seats above are for joining a friend. */
        int softCapPerTeam;
        List<Base> bases;
        /** An enemy tank inside a base loses this share of its max health per second (no killer). */
        double baseDamagePerSecond;
        /** A tank inside its own base gets this share of its max health back per second. */
        double baseHealPerSecond;

        public int count() {
            return bases.size();
        }

        /** @return the base of the team; team ids start at 1 */
        public Base base(int team) {
            return bases.get(team - 1);
        }
    }

    /** A base: a rectangle in which its team spawns. Shots end at its border, in both directions; no shapes or gems inside. */
    @Value
    public static class Base {
        int team;
        double minX;
        double minZ;
        double maxX;
        double maxZ;

        public boolean contains(double x, double z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }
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
        int teamCount = teams == null || teams.bases == null ? 0 : teams.bases.size();
        problems.check(teamCount == expected.teams() && (teams == null) == (expected.teams() == 0), file,
                "teams: a base for each of the " + expected.teams() + " teams of the mode, and no teams part in a mode without teams");
        if (teams != null) {
            checkTeams(file, problems);
        }
    }

    private void checkTeams(String file, Problems problems) {
        List<Base> bases = teams.bases;
        problems.check(bases != null && bases.size() >= 2 && bases.size() <= 4, file, "teams.bases: one base per team, 2 to 4 teams");
        if (bases == null) {
            return;
        }
        int n = bases.size();
        problems.check(teams.seatsPerTeam >= 1 && seats == n * teams.seatsPerTeam && teams.softCapPerTeam >= 1
                && teams.softCapPerTeam <= teams.seatsPerTeam && softCap == n * teams.softCapPerTeam, file,
                "seats = teams × teams.seatsPerTeam and softCap = teams × teams.softCapPerTeam (softCapPerTeam ≤ seatsPerTeam)");
        problems.check(teams.baseDamagePerSecond > 0 && teams.baseDamagePerSecond <= 1 && teams.baseHealPerSecond >= 0
                && teams.baseHealPerSecond <= 1, file, "teams.baseDamagePerSecond in (0, 1], teams.baseHealPerSecond in [0, 1]");
        for (int i = 0; i < n; i++) {
            Base b = bases.get(i);
            problems.check(b.team == i + 1, file, "teams.bases: the team ids are 1, 2, … in order");
            problems.check(b.minX < b.maxX && b.minZ < b.maxZ && b.minX >= -mapHalfSize && b.maxX <= mapHalfSize
                    && b.minZ >= -mapHalfSize && b.maxZ <= mapHalfSize, file, "teams.bases: min < max, inside the map");
            for (int j = 0; j < i; j++) {
                Base o = bases.get(j);
                problems.check(b.maxX < o.minX || o.maxX < b.minX || b.maxZ < o.minZ || o.maxZ < b.minZ, file,
                        "teams.bases: bases don't overlap");
            }
        }
    }
}
