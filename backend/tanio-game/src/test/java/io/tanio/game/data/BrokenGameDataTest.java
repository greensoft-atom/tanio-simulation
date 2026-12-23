package io.tanio.game.data;

import static io.tanio.game.data.GameDataTest.DATA;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import org.junit.jupiter.api.Test;

/** A broken file stops the start, and the message names every problem, not only the first. */
class BrokenGameDataTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void brokenClasses() throws IOException {
        ArrayNode rows = (ArrayNode) read(TankClasses.FILE);
        ((ObjectNode) rows.get(3)).put("index", 7);
        ((ObjectNode) rows.get(5)).put("parent", "Nobody");
        ((ObjectNode) rows.get(0).get("base")).put("reload", 0);
        for (int i = 0; i < rows.size(); i++) {
            if ("Soultaker".equals(rows.get(i).get("id").asText())) {
                ((ObjectNode) rows.get(i)).remove("drones");
            }
        }
        TankClass[] classes = JSON.treeToValue(rows, TankClass[].class);

        assertThatThrownBy(() -> new TankClasses(Arrays.asList(classes)))
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("classes.json HexaBackCanon: index must be 3")
                .hasMessageContaining("classes.json Septa: wrong place in the tree")
                .hasMessageContaining("classes.json SimpleCanon: base.reload must be more than 0")
                .hasMessageContaining("classes.json Soultaker: a drone class needs drones");
    }

    @Test
    void brokenRulesAndNames() throws IOException {
        ObjectNode battle = (ObjectNode) read(BattleRules.FILE);
        ((ObjectNode) battle.get("tank")).put("radius", 0);
        ArrayNode offsets = (ArrayNode) battle.get("drones").get("offsets");
        while (offsets.size() > 5) {
            offsets.remove(offsets.size() - 1);
        }
        GameData data = new GameData(1, DATA.getClasses(), JSON.treeToValue(battle, BattleRules.class), DATA.getBuffs(),
                DATA.getShapes(), new EnumMap<>(Mode.class), Arrays.asList("Hero", "Hero", "x", "1234"));

        assertThatThrownBy(data::validate)
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("battle.json: tank: a size more than 0")
                .hasMessageContaining("battle.json: drones.offsets needs one offset per place on the ring: 14")
                .hasMessageContaining("modes/ffa.json: the file of FFA is needed")
                .hasMessageContaining("bot-names.json: at least 50 names")
                .hasMessageContaining("bot-names.json: a name is there twice")
                .hasMessageContaining("\"x\" isn't a valid nickname")
                .hasMessageContaining("\"1234\" isn't a valid nickname");
    }

    @Test
    void brokenShapesAndBuffs() throws IOException {
        ShapeType[] shapes = JSON.treeToValue(read(GameData.SHAPES_FILE), ShapeType[].class);
        Buff[] buffs = JSON.treeToValue(read(GameData.BUFFS_FILE), Buff[].class);
        GameData data = new GameData(1, DATA.getClasses(), DATA.getBattle(), Arrays.asList(buffs[1], buffs[0]),
                Collections.singletonList(shapes[0]), DATA.getModes(), DATA.getBotNames());

        assertThatThrownBy(data::validate)
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("buffs.json: buff #0: index 0")
                .hasMessageContaining("shapes.json: the shares add up to 0.6, not 1");
    }

    @Test
    void brokenTeams() throws IOException {
        ObjectNode file = (ObjectNode) read(Mode.TEAMS2.file());
        ObjectNode teams = (ObjectNode) file.get("teams");
        teams.put("seatsPerTeam", 9);
        teams.put("baseDamagePerSecond", 0);
        ArrayNode bases = (ArrayNode) teams.get("bases");
        ((ObjectNode) bases.get(1)).put("team", 1).put("minX", -150).put("minZ", -150);
        EnumMap<Mode, ModeRules> modes = new EnumMap<>(DATA.getModes());
        modes.put(Mode.TEAMS2, JSON.treeToValue(file, ModeRules.class));
        GameData data = new GameData(1, DATA.getClasses(), DATA.getBattle(), DATA.getBuffs(), DATA.getShapes(), modes,
                DATA.getBotNames());

        assertThatThrownBy(data::validate)
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("modes/teams2.json: seats = teams × teams.seatsPerTeam")
                .hasMessageContaining("modes/teams2.json: teams.baseDamagePerSecond in (0, 1]")
                .hasMessageContaining("modes/teams2.json: teams.bases: the team ids are 1, 2, … in order")
                .hasMessageContaining("modes/teams2.json: teams.bases: bases don't overlap");

        ObjectNode noTeams = (ObjectNode) read(Mode.TEAMS2.file());
        noTeams.remove("teams");
        modes.put(Mode.TEAMS2, JSON.treeToValue(noTeams, ModeRules.class));
        GameData without = new GameData(1, DATA.getClasses(), DATA.getBattle(), DATA.getBuffs(), DATA.getShapes(), modes,
                DATA.getBotNames());
        assertThatThrownBy(without::validate)
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("modes/teams2.json: teams: a base for each of the 2 teams of the mode");

        ObjectNode spawnAreas = (ObjectNode) read(Mode.TEAMS2.file());
        ((ObjectNode) spawnAreas.get("teams")).put("spawnAreas", true);
        modes.put(Mode.TEAMS2, JSON.treeToValue(spawnAreas, ModeRules.class));
        ObjectNode tag = (ObjectNode) read(Mode.TAG.file());
        ((ObjectNode) tag.get("teams")).put("baseHealPerSecond", 0.1);
        modes.put(Mode.TAG, JSON.treeToValue(tag, ModeRules.class));
        GameData areas = new GameData(1, DATA.getClasses(), DATA.getBattle(), DATA.getBuffs(), DATA.getShapes(), modes,
                DATA.getBotNames());
        assertThatThrownBy(areas::validate)
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("modes/teams2.json: teams.spawnAreas: only in Tag")
                .hasMessageContaining("modes/teams2.json: teams.spawnAreas: baseDamagePerSecond and baseHealPerSecond are 0")
                .hasMessageContaining("modes/tag.json: teams.spawnAreas: baseDamagePerSecond and baseHealPerSecond are 0");
    }

    @Test
    void brokenMaze() throws IOException {
        ObjectNode file = (ObjectNode) read(Mode.MAZE.file());
        ObjectNode maze = (ObjectNode) file.get("maze");
        ArrayNode rows = (ArrayNode) maze.get("rows");
        rows.set(0, JSON.getNodeFactory().textNode("..x............."));
        ((ObjectNode) file.get("bots")).put("allowed", true);
        EnumMap<Mode, ModeRules> modes = new EnumMap<>(DATA.getModes());
        modes.put(Mode.MAZE, JSON.treeToValue(file, ModeRules.class));
        ObjectNode ffa = (ObjectNode) read(Mode.FFA.file());
        ffa.set("maze", maze);
        modes.put(Mode.FFA, JSON.treeToValue(ffa, ModeRules.class));
        assertThatThrownBy(new GameData(1, DATA.getClasses(), DATA.getBattle(), DATA.getBuffs(), DATA.getShapes(), modes,
                DATA.getBotNames())::validate)
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("modes/maze.json: maze: no bots")
                .hasMessageContaining("modes/maze.json: maze.rows: as many cells per row as rows, each '#' (a wall) or '.' (open)")
                .hasMessageContaining("modes/ffa.json: maze: only and always in Maze");

        ObjectNode closed = (ObjectNode) read(Mode.MAZE.file());
        ArrayNode closedRows = (ArrayNode) closed.get("maze").get("rows");
        closedRows.set(0, JSON.getNodeFactory().textNode(".#.............."));
        closedRows.set(1, JSON.getNodeFactory().textNode("##.###..###.##.."));
        ((ObjectNode) closed.get("maze")).put("cellSize", 25);
        modes = new EnumMap<>(DATA.getModes());
        modes.put(Mode.MAZE, JSON.treeToValue(closed, ModeRules.class));
        assertThatThrownBy(new GameData(1, DATA.getClasses(), DATA.getBattle(), DATA.getBuffs(), DATA.getShapes(), modes,
                DATA.getBotNames())::validate)
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("modes/maze.json: maze.rows: 4 to 64 rows that cover the map")
                .hasMessageContaining("modes/maze.json: maze.rows: every open cell can be reached from every other");

        ObjectNode small = (ObjectNode) read(Mode.MAZE.file());
        small.put("mapHalfSize", 160.5).put("tankBorder", 150);
        ((ObjectNode) small.get("maze")).put("cellSize", 10);
        ((ArrayNode) small.get("maze").get("rows")).set(3, JSON.getNodeFactory().textNode("...##.#..#.##.."));
        modes.put(Mode.MAZE, JSON.treeToValue(small, ModeRules.class));
        assertThatThrownBy(new GameData(1, DATA.getClasses(), DATA.getBattle(), DATA.getBuffs(), DATA.getShapes(), modes,
                DATA.getBotNames())::validate)
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("modes/maze.json: mapHalfSize: a whole number")
                .hasMessageContaining("modes/maze.json: maze: tankBorder at least mapHalfSize − cellSize / 4")
                .hasMessageContaining("modes/maze.json: maze.cellSize: at least 2 × (the largest tank radius + tankSpawn.freeDistance)")
                .hasMessageContaining("modes/maze.json: maze.rows: as many cells per row as rows");

        ObjectNode noMaze = (ObjectNode) read(Mode.MAZE.file());
        noMaze.remove("maze");
        modes.put(Mode.MAZE, JSON.treeToValue(noMaze, ModeRules.class));
        assertThatThrownBy(new GameData(1, DATA.getClasses(), DATA.getBattle(), DATA.getBuffs(), DATA.getShapes(), modes,
                DATA.getBotNames())::validate)
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("modes/maze.json: maze: only and always in Maze");
        ObjectNode full = (ObjectNode) read(Mode.MAZE.file());
        ArrayNode fullRows = (ArrayNode) full.get("maze").get("rows");
        for (int row = 1; row < 15; row++) {
            fullRows.set(row, JSON.getNodeFactory().textNode("################"));
        }
        modes.put(Mode.MAZE, JSON.treeToValue(full, ModeRules.class));
        assertThatThrownBy(new GameData(1, DATA.getClasses(), DATA.getBattle(), DATA.getBuffs(), DATA.getShapes(), modes,
                DATA.getBotNames())::validate)
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("modes/maze.json: maze.rows: at least half of the cells are open")
                .hasMessageContaining("modes/maze.json: maze.rows: every open cell can be reached from every other");
    }

    @Test
    void brokenMatchAndDominators() throws IOException {
        ObjectNode file = (ObjectNode) read(Mode.DOMINATION.file());
        ObjectNode match = (ObjectNode) file.get("match");
        match.put("minHumans", 10);
        match.put("intermissionSeconds", 1);
        ((ObjectNode) file.get("bots")).put("allowed", true);
        ObjectNode domination = (ObjectNode) file.get("domination");
        domination.put("tankClass", "Nope");
        ((ObjectNode) ((ArrayNode) domination.get("dominators")).get(0)).put("x", -210).put("z", -210);
        EnumMap<Mode, ModeRules> modes = new EnumMap<>(DATA.getModes());
        modes.put(Mode.DOMINATION, JSON.treeToValue(file, ModeRules.class));
        ObjectNode ffa = (ObjectNode) read(Mode.FFA.file());
        ffa.set("match", match);
        modes.put(Mode.FFA, JSON.treeToValue(ffa, ModeRules.class));
        GameData data = new GameData(1, DATA.getClasses(), DATA.getBattle(), DATA.getBuffs(), DATA.getShapes(), modes,
                DATA.getBotNames());

        assertThatThrownBy(data::validate)
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("modes/domination.json: match.minHumans: 1 to the soft cap of a team")
                .hasMessageContaining("modes/domination.json: match: timeLimitSeconds 60 to 3600, intermissionSeconds 5 to 120")
                .hasMessageContaining("modes/domination.json: match modes have no bots (D47)")
                .hasMessageContaining("modes/domination.json: domination.tankClass: a class of classes.json")
                .hasMessageContaining("modes/domination.json: domination.dominators: not in a base")
                .hasMessageContaining("modes/ffa.json: match: needed in a match mode (FFA isn't one)");
    }

    @Test
    void brokenGuildMatch() throws IOException {
        ObjectNode file = (ObjectNode) read(Mode.GUILD_WAR.file());
        ObjectNode guildMatch = (ObjectNode) file.get("guildMatch");
        guildMatch.put("warmUpSeconds", 1).put("startLevel", 99).put("respawnDelaySeconds", 60).put("showUpPercent", 0);
        ((ObjectNode) file.get("match")).put("overtimeSeconds", -1);
        file.remove("kills");
        file.put("respawn", false);
        EnumMap<Mode, ModeRules> modes = new EnumMap<>(DATA.getModes());
        modes.put(Mode.GUILD_WAR, JSON.treeToValue(file, ModeRules.class));
        ObjectNode domination = (ObjectNode) read(Mode.DOMINATION.file());
        domination.set("guildMatch", guildMatch);
        domination.set("kills", JSON.createObjectNode().put("perPlayer", 6));
        modes.put(Mode.DOMINATION, JSON.treeToValue(domination, ModeRules.class));
        GameData data = new GameData(1, DATA.getClasses(), DATA.getBattle(), DATA.getBuffs(), DATA.getShapes(), modes,
                DATA.getBotNames());

        assertThatThrownBy(data::validate)
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("modes/guild-war.json: guildMatch.warmUpSeconds: 5 to 120")
                .hasMessageContaining("modes/guild-war.json: guildMatch: startLevel at least 1 (and up to levels.max of battle.json),"
                        + " respawnDelaySeconds 0 to 30")
                .hasMessageContaining("modes/guild-war.json: guildMatch.showUpPercent: 1 to 100")
                .hasMessageContaining("modes/guild-war.json: guildMatch: a guild mode has respawns")
                .hasMessageContaining("modes/guild-war.json: guildMatch.startLevel: up to levels.max of battle.json")
                .hasMessageContaining("modes/guild-war.json: match.overtimeSeconds: 0 to 600")
                .hasMessageContaining("modes/guild-war.json: kills: only and always in Guild War")
                .hasMessageContaining("modes/domination.json: guildMatch: only and always in the guild modes")
                .hasMessageContaining("modes/domination.json: kills: only and always in Guild War");
    }

    @Test
    void brokenClash() throws IOException {
        ObjectNode clash = (ObjectNode) read(Mode.GUILD_CLASH.file());
        ((ObjectNode) clash.get("clash")).put("goal", 5);
        ((ObjectNode) clash.get("domination")).put("holdAllSeconds", 60);
        ObjectNode domination = (ObjectNode) read(Mode.DOMINATION.file());
        ((ObjectNode) domination.get("domination")).put("holdAllSeconds", 0);
        domination.set("clash", clash.get("clash"));
        ObjectNode teams4 = (ObjectNode) read(Mode.TEAMS4.file());
        teams4.set("domination", clash.get("domination"));
        EnumMap<Mode, ModeRules> modes = new EnumMap<>(DATA.getModes());
        modes.put(Mode.GUILD_CLASH, JSON.treeToValue(clash, ModeRules.class));
        modes.put(Mode.DOMINATION, JSON.treeToValue(domination, ModeRules.class));
        modes.put(Mode.TEAMS4, JSON.treeToValue(teams4, ModeRules.class));
        GameData data = new GameData(1, DATA.getClasses(), DATA.getBattle(), DATA.getBuffs(), DATA.getShapes(), modes,
                DATA.getBotNames());

        String holdAll = "domination.holdAllSeconds: at least 1 in Domination and Guild War, 0 in Guild Clash (holding gives points there)";
        assertThatThrownBy(data::validate)
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("modes/guild-clash.json: clash: pointsPerKill 1 to 10, secondsPerPoint 1 to 60, goal 10 to 1000")
                .hasMessageContaining("modes/guild-clash.json: " + holdAll)
                .hasMessageContaining("modes/domination.json: " + holdAll)
                .hasMessageContaining("modes/domination.json: clash: only and always in Guild Clash")
                .hasMessageContaining("modes/teams4.json: domination: always in Domination and Guild Clash, in Guild War for its DOMINATION"
                        + " rule set (D183), nowhere else");
    }

    @Test
    void aTypingMistakeInAFileIsAnError() {
        assertThatThrownBy(() -> GameFiles.read("test/unknown-field.json", GameData.VersionFile.class))
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("test/unknown-field.json can't be read")
                .hasMessageContaining("versoin");
        assertThatThrownBy(() -> GameFiles.read("test/no-such-file.json", GameData.VersionFile.class))
                .isInstanceOf(GameDataException.class)
                .hasMessageContaining("test/no-such-file.json is missing");
    }

    private static JsonNode read(String file) throws IOException {
        try (InputStream in = GameData.class.getResourceAsStream(GameFiles.FOLDER + file)) {
            return JSON.readTree(in);
        }
    }
}
