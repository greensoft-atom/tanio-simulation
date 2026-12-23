package io.tanio.game.data;

import java.util.Collections;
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
    /** Match modes (game-modes.md §8, D163): the phases and the rules of a counted match; null in endless modes. */
    Match match;
    /**
     * Domination (game-modes.md §8), the centre of Guild Clash (§12) and the DOMINATION rule set of Guild War (§9, D183): the
     * dominators; null in every other mode.
     */
    Domination domination;
    /** The guild modes (guild-battles.md §2, D165): closed rooms with a warm-up and a start level; null in every other mode. */
    GuildMatch guildMatch;
    /** Guild War (D165): the KILLS goal; null in every other mode. */
    Kills kills;
    /** Maze (game-modes.md §11, D177): the walls; null in every other mode. */
    Maze maze;
    /** Guild Clash (game-modes.md §12, D178): the points and the goal; null in every other mode. */
    Clash clash;

    public boolean hasTeams() {
        return teams != null;
    }

    public boolean isMatch() {
        return match != null;
    }

    /** The battle level of every new life in a room of the mode: 1, in the guild modes guildMatch.startLevel. */
    public int startLevel() {
        return guildMatch == null ? 1 : guildMatch.startLevel;
    }

    /** How long a dead tank waits before Respawn starts its next life: 0, in the guild modes guildMatch.respawnDelaySeconds. */
    public int respawnDelaySeconds() {
        return guildMatch == null ? 0 : guildMatch.respawnDelaySeconds;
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
        /**
         * Tag (D176): the bases are only where a team spawns. No base defense, no healing, shots and drones pass their borders, mines
         * may lie in them; baseDamagePerSecond and baseHealPerSecond are 0. False (the default) in every other team mode.
         */
        boolean spawnAreas;

        public int count() {
            return bases.size();
        }

        /** The bases with the rules of a base (defense, healing, shots end at the border): all of them, none in Tag. */
        public List<Base> safeBases() {
            return spawnAreas ? Collections.<Base>emptyList() : bases;
        }

        /** @return the base of the team; team ids start at 1 */
        public Base base(int team) {
            return bases.get(team - 1);
        }
    }

    /**
     * The rules of a match room (game-modes.md §8, D163): WAITING until every team has minHumans humans, RUNNING up to the time
     * limit, INTERMISSION, then the next match. They are game data, not switches: the game-server decides them, and it has no
     * settings of its own.
     */
    @Value
    public static class Match {
        int timeLimitSeconds;
        int intermissionSeconds;
        /** Humans per team that a match needs to start, and to count (for at least half of its time). */
        int minHumans;
        /** A player qualifies with this many active seconds in the match (and in the room at the end). */
        int minActiveSeconds;
        /** A team without a connected human for this long gives the match up (FORFEIT). */
        int forfeitSeconds;
        /** A tie at the time limit: so much more time, in which the next lead wins; then a draw. 0: a draw at once. */
        int overtimeSeconds;
    }

    /**
     * A guild match room (guild-battles.md §2, D165, D174): closed, for one match of the lobby with its lineup. A warm-up without
     * damage, then one match, its end screen (match.intermissionSeconds), and the room closes.
     */
    @Value
    public static class GuildMatch {
        /** From the opening of the room: nothing takes damage, the players come in. */
        int warmUpSeconds;
        /** The battle level of every life, with its skill points and a class choice; a respawn keeps half the level, but this many. */
        int startLevel;
        int respawnDelaySeconds;
        /** At the end of the warm-up a side needs this share of its lineup connected (rounded up), else it loses by forfeit. */
        int showUpPercent;
    }

    /**
     * The walls of Maze (D177): a square grid of square cells over the whole map, static for the life of a room. The game-server
     * sends it in the Welcome packet (message Walls), so a new layout needs no new client.
     */
    @Value
    public static class Maze {
        static final char WALL = '#';
        static final char OPEN = '.';

        /** The side of a cell in u: a cell holds the largest tank and shape. */
        int cellSize;
        /** The rows of the grid from the top of the map (+z) down, each from the left (−x): '#' a wall, '.' open. */
        List<String> rows;

        /** Cells per side. */
        public int size() {
            return rows.size();
        }

        /** @param row from the top (+z); col from the left (−x) */
        public boolean isWall(int col, int row) {
            return rows.get(row).charAt(col) == WALL;
        }
    }

    /** The points of Guild Clash (D178): per kill of a tank of another side, per so many seconds of holding the centre; the goal. */
    @Value
    public static class Clash {
        int pointsPerKill;
        int secondsPerPoint;
        /** The first side with so many points wins. */
        int goal;
    }

    /** The KILLS goal of Guild War: the first side to perPlayer × the players of a side (the larger side) wins. */
    @Value
    public static class Kills {
        int perPlayer;
    }

    /** Domination (game-modes.md §8): the dominators and how they change hands. */
    @Value
    public static class Domination {
        /** The places of the dominators, in the order of their names (A, B, …). */
        List<Dominator> dominators;
        /** The tank class of a dominator (classes.json) and its battle level: its guns. */
        String tankClass;
        int level;
        /** Its max health is the class's at that level times this. */
        double healthFactor;
        /** It aims at the nearest enemy within this distance. */
        double range;
        /** At 0 health it goes to the team that dealt it the most damage in this many seconds. */
        int captureWindowSeconds;
        /** Domination and Guild War: a team that holds all of them this long wins (GOAL). 0 in Guild Clash, where holding gives points. */
        int holdAllSeconds;
    }

    @Value
    public static class Dominator {
        String name;
        double x;
        double z;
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
        problems.check(mapHalfSize == Math.rint(mapHalfSize), file, "mapHalfSize: a whole number (the Welcome sends it as one)");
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
            problems.check(!teams.spawnAreas || expected == Mode.TAG, file, "teams.spawnAreas: only in Tag");
        }
        problems.check(isMatch() == expected.isMatch(), file, "match: needed in a match mode (" + expected
                + (expected.isMatch() ? " is one)" : " isn't one)"));
        if (match != null) {
            checkMatch(file, problems);
        }
        problems.check(domination != null ? expected == Mode.DOMINATION || expected == Mode.GUILD_CLASH || expected == Mode.GUILD_WAR
                : expected != Mode.DOMINATION && expected != Mode.GUILD_CLASH, file,
                "domination: always in Domination and Guild Clash, in Guild War for its DOMINATION rule set (D183), nowhere else");
        if (domination != null) {
            checkDomination(file, expected, problems);
        }
        problems.check((guildMatch != null) == expected.isClosed(), file, "guildMatch: only and always in the guild modes");
        if (guildMatch != null) {
            checkGuildMatch(file, problems);
        }
        problems.check((kills != null) == (expected == Mode.GUILD_WAR), file, "kills: only and always in Guild War");
        if (kills != null) {
            problems.check(kills.perPlayer >= 1 && kills.perPlayer <= 100, file, "kills.perPlayer: 1 to 100");
        }
        problems.check((clash != null) == (expected == Mode.GUILD_CLASH), file, "clash: only and always in Guild Clash");
        if (clash != null) {
            problems.check(clash.pointsPerKill >= 1 && clash.pointsPerKill <= 10 && clash.secondsPerPoint >= 1
                    && clash.secondsPerPoint <= 60 && clash.goal >= 10 && clash.goal <= 1000, file,
                    "clash: pointsPerKill 1 to 10, secondsPerPoint 1 to 60, goal 10 to 1000");
        }
        problems.check((maze != null) == (expected == Mode.MAZE), file, "maze: only and always in Maze");
        if (maze != null) {
            checkMaze(file, problems);
        }
    }

    private void checkMaze(String file, Problems problems) {
        problems.check(bots == null || !bots.allowed, file, "maze: no bots (they would need ways around the walls)");
        problems.check(maze.cellSize >= 10 && maze.cellSize <= 40, file, "maze.cellSize: 10 to 40 u");
        problems.check(tankBorder >= mapHalfSize - maze.cellSize / 4.0, file,
                "maze: tankBorder at least mapHalfSize − cellSize / 4, so a tank reaches the middle of every cell at the edge");
        int n = maze.rows == null ? 0 : maze.rows.size();
        problems.check(n >= 4 && n <= 64 && n * maze.cellSize == 2 * mapHalfSize, file,
                "maze.rows: 4 to 64 rows that cover the map: rows × cellSize = 2 × mapHalfSize");
        if (n == 0) {
            return;
        }
        boolean square = true;
        int open = 0;
        for (String row : maze.rows) {
            square &= row != null && row.length() == n && row.chars().allMatch(c -> c == Maze.WALL || c == Maze.OPEN);
            open += row == null ? 0 : (int) row.chars().filter(c -> c == Maze.OPEN).count();
        }
        problems.check(square, file, "maze.rows: as many cells per row as rows, each '#' (a wall) or '.' (open)");
        if (!square) {
            return;
        }
        problems.check(2 * open >= n * n, file, "maze.rows: at least half of the cells are open");
        problems.check(open > 0 && reachable(n) == open, file, "maze.rows: every open cell can be reached from every other");
    }

    /** The open cells that can be reached from the first one, side by side (not across a corner). */
    private int reachable(int n) {
        boolean[] seen = new boolean[n * n];
        int[] queue = new int[n * n];
        int head = 0;
        int tail = 0;
        for (int i = 0; i < n * n && tail == 0; i++) {
            if (!maze.isWall(i % n, i / n)) {
                seen[i] = true;
                queue[tail++] = i;
            }
        }
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (head < tail) {
            int cell = queue[head++];
            for (int[] side : sides) {
                int col = cell % n + side[0];
                int row = cell / n + side[1];
                if (col >= 0 && col < n && row >= 0 && row < n && !seen[row * n + col] && !maze.isWall(col, row)) {
                    seen[row * n + col] = true;
                    queue[tail++] = row * n + col;
                }
            }
        }
        return tail;
    }

    private void checkGuildMatch(String file, Problems problems) {
        GuildMatch g = guildMatch;
        problems.check(g.warmUpSeconds >= 5 && g.warmUpSeconds <= 120, file, "guildMatch.warmUpSeconds: 5 to 120");
        problems.check(g.startLevel >= 1 && g.respawnDelaySeconds >= 0 && g.respawnDelaySeconds <= 30, file,
                "guildMatch: startLevel at least 1 (and up to levels.max of battle.json), respawnDelaySeconds 0 to 30");
        problems.check(g.showUpPercent >= 1 && g.showUpPercent <= 100, file, "guildMatch.showUpPercent: 1 to 100");
        problems.check(respawn, file, "guildMatch: a guild mode has respawns");
    }

    private void checkMatch(String file, Problems problems) {
        problems.check(match.timeLimitSeconds >= 60 && match.timeLimitSeconds <= 3600 && match.intermissionSeconds >= 5
                && match.intermissionSeconds <= 120, file, "match: timeLimitSeconds 60 to 3600, intermissionSeconds 5 to 120");
        problems.check(match.minHumans >= 1 && (teams == null || match.minHumans <= teams.softCapPerTeam), file,
                "match.minHumans: 1 to the soft cap of a team");
        problems.check(match.minActiveSeconds >= 0 && match.minActiveSeconds <= match.timeLimitSeconds && match.forfeitSeconds >= 5,
                file, "match: minActiveSeconds 0 to the time limit, forfeitSeconds at least 5");
        problems.check(match.overtimeSeconds >= 0 && match.overtimeSeconds <= 600, file, "match.overtimeSeconds: 0 to 600");
        problems.check(bots == null || !bots.allowed, file, "match modes have no bots (D47)");
        problems.check(teams != null, file, "a match mode has teams");
    }

    private void checkDomination(String file, Mode expected, Problems problems) {
        Domination d = domination;
        problems.check(d.dominators != null && !d.dominators.isEmpty() && d.dominators.size() <= 8, file,
                "domination.dominators: 1 to 8");
        problems.check(d.tankClass != null && d.level >= 1 && d.healthFactor >= 1 && d.range > 0 && d.captureWindowSeconds >= 1, file,
                "domination: tankClass, level ≥ 1, healthFactor ≥ 1, range > 0, captureWindowSeconds ≥ 1");
        problems.check(expected == Mode.GUILD_CLASH ? d.holdAllSeconds == 0 : d.holdAllSeconds >= 1, file,
                "domination.holdAllSeconds: at least 1 in Domination and Guild War, 0 in Guild Clash (holding gives points there)");
        if (d.dominators == null) {
            return;
        }
        for (Dominator dominator : d.dominators) {
            problems.check(dominator.name != null && !dominator.name.isEmpty() && Math.abs(dominator.x) < tankBorder
                    && Math.abs(dominator.z) < tankBorder, file, "domination.dominators: a name, inside the map");
            for (Base base : teams == null || teams.bases == null ? Collections.<Base>emptyList() : teams.bases) {
                problems.check(!base.contains(dominator.x, dominator.z), file, "domination.dominators: not in a base");
            }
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
        if (teams.spawnAreas) {
            problems.check(teams.baseDamagePerSecond == 0 && teams.baseHealPerSecond == 0, file,
                    "teams.spawnAreas: baseDamagePerSecond and baseHealPerSecond are 0");
        } else {
            problems.check(teams.baseDamagePerSecond > 0 && teams.baseDamagePerSecond <= 1 && teams.baseHealPerSecond >= 0
                    && teams.baseHealPerSecond <= 1, file, "teams.baseDamagePerSecond in (0, 1], teams.baseHealPerSecond in [0, 1]");
        }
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
