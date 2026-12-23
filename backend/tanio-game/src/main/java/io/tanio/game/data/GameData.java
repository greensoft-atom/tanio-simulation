package io.tanio.game.data;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.Getter;
import lombok.Value;

/**
 * All game data files of the folder gamedata (realtime-and-rooms.md §7), loaded and checked together. A broken file stops
 * the start with a message that names every problem. Shared by all rooms and never changed after loading.
 */
@Getter
public final class GameData {

    @Value
    static class VersionFile {
        int version;
    }

    static final String VERSION_FILE = "version.json";
    static final String BUFFS_FILE = "buffs.json";
    static final String SHAPES_FILE = "shapes.json";
    static final String BOT_NAMES_FILE = "bot-names.json";
    /** The rule of player nicknames (player-service), so that bots look like players. */
    private static final Pattern NICKNAME = Pattern.compile("(?=.*[A-Za-z])[A-Za-z0-9_]{2,16}");

    /** The number of this set of files: Welcome.gameDataVersion and GET /api/v1/config. */
    private final int version;
    private final TankClasses classes;
    private final BattleRules battle;
    private final List<Buff> buffs;
    private final List<ShapeType> shapes;
    private final Map<Mode, ModeRules> modes;
    private final List<String> botNames;

    /** Only for {@link #load()} and tests; call {@link #validate()} before use. */
    GameData(int version, TankClasses classes, BattleRules battle, List<Buff> buffs, List<ShapeType> shapes,
            Map<Mode, ModeRules> modes, List<String> botNames) {
        this.version = version;
        this.classes = classes;
        this.battle = battle;
        this.buffs = Collections.unmodifiableList(buffs);
        this.shapes = Collections.unmodifiableList(shapes);
        this.modes = Collections.unmodifiableMap(modes);
        this.botNames = Collections.unmodifiableList(botNames);
    }

    /** Reads and checks all files. */
    public static GameData load() {
        Map<Mode, ModeRules> modes = new EnumMap<>(Mode.class);
        for (Mode mode : Mode.values()) {
            if (GameData.class.getResource(GameFiles.FOLDER + mode.file()) != null) {
                modes.put(mode, GameFiles.read(mode.file(), ModeRules.class));
            }
        }
        GameData data = new GameData(readVersion(), TankClasses.load(), GameFiles.read(BattleRules.FILE, BattleRules.class),
                Arrays.asList(GameFiles.read(BUFFS_FILE, Buff[].class)), Arrays.asList(GameFiles.read(SHAPES_FILE, ShapeType[].class)),
                modes, Arrays.asList(GameFiles.read(BOT_NAMES_FILE, String[].class)));
        data.validate();
        return data;
    }

    /** @throws GameDataException that names every broken rule of every file */
    void validate() {
        Problems problems = new Problems();
        check(problems);
        problems.throwIfAny();
    }

    /** Only the number of the files, for services that need nothing else (identity-service for GET /config). */
    public static int readVersion() {
        int version = GameFiles.read(VERSION_FILE, VersionFile.class).getVersion();
        if (version < 1) {
            throw new GameDataException(Collections.singletonList(VERSION_FILE + ": version must be 1 or more"));
        }
        return version;
    }

    /** The modes that have a file. */
    public Set<Mode> modes() {
        return modes.keySet();
    }

    /** @throws IllegalArgumentException if the mode has no file */
    public ModeRules mode(Mode mode) {
        ModeRules rules = modes.get(mode);
        if (rules == null) {
            throw new IllegalArgumentException("The mode " + mode + " has no game data file");
        }
        return rules;
    }

    /** @param index the buff id of the protocol */
    public Optional<Buff> buff(int index) {
        return index >= 0 && index < buffs.size() ? Optional.of(buffs.get(index)) : Optional.empty();
    }

    /** @param index the shape type of the protocol */
    public Optional<ShapeType> shape(int index) {
        return index >= 0 && index < shapes.size() ? Optional.of(shapes.get(index)) : Optional.empty();
    }

    private void check(Problems problems) {
        battle.check(problems);
        checkBuffs(problems);
        checkShapes(problems);
        problems.check(modes.containsKey(Mode.FFA), "modes/ffa.json", "the file of FFA is needed");
        modes.forEach((mode, rules) -> rules.check(mode.file(), mode, problems));
        modes.forEach((mode, rules) -> {
            ModeRules.Domination d = rules.getDomination();
            problems.check(d == null || d.getTankClass() == null || classes.find(d.getTankClass()).isPresent(), mode.file(),
                    "domination.tankClass: a class of classes.json");
            problems.check(battle.getLevels() == null || rules.startLevel() <= battle.getLevels().getMax(), mode.file(),
                    "guildMatch.startLevel: up to levels.max of battle.json");
            checkMazeCells(mode, rules, problems);
        });
        checkBotNames(problems);
        int mostDrones = classes.all().stream().filter(c -> c.getDrones() != null).mapToInt(c -> c.getDrones().getCount()).max().orElse(0);
        List<Point> offsets = battle.getDrones() == null ? null : battle.getDrones().getOffsets();
        problems.check(offsets == null || offsets.size() >= mostDrones, BattleRules.FILE,
                "drones.offsets needs one offset per place on the ring: " + mostDrones + " (classes.json)");
    }

    /** A cell of Maze holds the largest tank with its spawn distance, and the largest shape and gem (D177). */
    private void checkMazeCells(Mode mode, ModeRules rules, Problems problems) {
        if (rules.getMaze() == null || battle.getTank() == null || rules.getTankSpawn() == null || battle.getGem() == null) {
            return;
        }
        double largestTank = battle.getTank().getRadius() * battle.getTank().getMaxScale();
        double largestThing = Math.max(battle.getGem().getSize(), shapes.stream().mapToDouble(ShapeType::getSize).max().orElse(0));
        int cell = rules.getMaze().getCellSize();
        problems.check(2 * (largestTank + rules.getTankSpawn().getFreeDistance()) <= cell && 2 * largestThing <= cell, mode.file(),
                "maze.cellSize: at least 2 × (the largest tank radius + tankSpawn.freeDistance) and 2 × the largest shape or gem");
    }

    private void checkBuffs(Problems problems) {
        problems.check(!buffs.isEmpty() && buffs.size() < 255, BUFFS_FILE, "1 to 254 buffs (255 means no buff)");
        for (int i = 0; i < buffs.size(); i++) {
            Buff buff = buffs.get(i);
            problems.check(buff.getIndex() == i && buff.getId() != null && buff.getName() != null && buff.getBonus() != null, BUFFS_FILE,
                    "buff #" + i + ": index " + i + ", id, name and bonus are needed");
            if (buff.getBonus() != null) {
                problems.check(Arrays.stream(Stat.values()).allMatch(s -> buff.getBonus().get(s) >= 0)
                        && Arrays.stream(Stat.values()).anyMatch(s -> buff.getBonus().get(s) > 0), BUFFS_FILE,
                        "buff #" + i + ": the bonus can't be negative and raises at least one stat");
            }
        }
    }

    private void checkShapes(Problems problems) {
        problems.check(!shapes.isEmpty() && shapes.size() <= 255, SHAPES_FILE, "1 to 255 shape types");
        double shares = 0;
        for (int i = 0; i < shapes.size(); i++) {
            ShapeType shape = shapes.get(i);
            problems.check(shape.getIndex() == i && shape.getId() != null && shape.getName() != null, SHAPES_FILE,
                    "shape #" + i + ": index " + i + ", id and name are needed");
            problems.check(shape.getHealth() > 0 && shape.getExp() >= 0 && shape.getSize() > 0 && shape.getShare() >= 0, SHAPES_FILE,
                    "shape #" + i + ": health and size more than 0, exp and share not negative");
            shares += shape.getShare();
        }
        problems.check(Math.abs(shares - 1) < 1e-9, SHAPES_FILE, "the shares add up to " + shares + ", not 1");
    }

    private void checkBotNames(Problems problems) {
        problems.check(botNames.size() >= 50, BOT_NAMES_FILE, "at least 50 names, so that a room rarely shows one twice");
        problems.check(new HashSet<>(botNames).size() == botNames.size(), BOT_NAMES_FILE, "a name is there twice");
        for (String name : botNames) {
            problems.check(name != null && NICKNAME.matcher(name).matches(), BOT_NAMES_FILE,
                    "\"" + name + "\" isn't a valid nickname: 2 to 16 letters, digits or _, with at least one letter");
        }
    }
}
