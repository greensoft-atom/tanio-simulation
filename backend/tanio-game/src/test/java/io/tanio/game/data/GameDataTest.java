package io.tanio.game.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

/** The game data files load, and they have the values of the client (docs/mobile-client/extracted). */
class GameDataTest {

    static final GameData DATA = GameData.load();

    private static final ObjectMapper JSON = new ObjectMapper();
    /** From the folder of the project tanio-game, as Maven and Eclipse run the tests. */
    private static final Path CLIENT = Paths.get("../../docs/mobile-client/extracted");

    @Test
    void everyFileLoads() {
        assertThat(DATA.getVersion()).isEqualTo(GameData.readVersion()).isPositive();
        assertThat(DATA.getClasses().all()).hasSize(31);
        assertThat(DATA.getClasses().root().getId()).isEqualTo("SimpleCanon");
        assertThat(DATA.getModes()).containsOnlyKeys(Mode.FFA, Mode.TEAMS2, Mode.TEAMS4, Mode.TAG, Mode.MAZE, Mode.DOMINATION,
                Mode.GUILD_WAR, Mode.GUILD_CLASH);
        assertThat(DATA.mode(Mode.FFA).hasTeams()).isFalse();
        ModeRules.Teams teams = DATA.mode(Mode.TEAMS2).getTeams();
        assertThat(teams.count()).isEqualTo(2);
        assertThat(teams.getSeatsPerTeam() * 2).isEqualTo(DATA.mode(Mode.TEAMS2).getSeats());
        assertThat(teams.base(1).contains(-170, -170)).isTrue();
        assertThat(teams.base(2).contains(170, 170)).isTrue();
        assertThat(teams.base(2).contains(0, 0)).isFalse();
        ModeRules.Teams four = DATA.mode(Mode.TEAMS4).getTeams();
        assertThat(four.count()).isEqualTo(4);
        assertThat(four.getSeatsPerTeam() * 4).isEqualTo(DATA.mode(Mode.TEAMS4).getSeats());
        assertThat(four.getSoftCapPerTeam() * 4).isEqualTo(DATA.mode(Mode.TEAMS4).getSoftCap());
        assertThat(four.base(3).contains(-210, 210)).as("Green: top left").isTrue();
        assertThat(four.base(4).contains(210, -210)).as("Purple: bottom right").isTrue();
        assertThat(teams.isSpawnAreas()).isFalse();
        assertThat(teams.safeBases()).hasSize(2);
        ModeRules tag = DATA.mode(Mode.TAG);
        assertThat(tag.isMatch() && tag.hasTeams() && !Mode.TAG.isClosed()).isTrue();
        assertThat(tag.getTeams().isSpawnAreas()).isTrue();
        assertThat(tag.getTeams().safeBases()).as("only where the teams spawn").isEmpty();
        assertThat(tag.getTeams().count()).isEqualTo(2);
        assertThat(tag.getMatch().getTimeLimitSeconds()).isEqualTo(600);
        assertThat(tag.getMatch().getOvertimeSeconds()).isZero();
        assertThat(tag.getBots().isAllowed()).isFalse();
        ModeRules maze = DATA.mode(Mode.MAZE);
        assertThat(maze.hasTeams() || maze.isMatch() || maze.getBots().isAllowed()).isFalse();
        assertThat(maze.getMaze().size() * maze.getMaze().getCellSize()).as("16 cells of 20 u: 320 × 320").isEqualTo(320);
        assertThat(maze.getMaze().isWall(0, 0)).as("the corners are open").isFalse();
        assertThat(maze.getMaze().isWall(1, 1)).as("2nd column of the 2nd row from the top").isTrue();
        assertThat(maze.getSeats()).isEqualTo(16);
        assertThat(DATA.mode(Mode.FFA).getMaze()).isNull();
        ModeRules domination = DATA.mode(Mode.DOMINATION);
        assertThat(domination.isMatch()).isTrue();
        assertThat(DATA.mode(Mode.TEAMS2).isMatch()).isFalse();
        assertThat(domination.getMatch().getMinHumans()).isEqualTo(3);
        assertThat(domination.getDomination().getDominators()).extracting(ModeRules.Dominator::getName).containsExactly("A", "B", "C", "D");
        assertThat(domination.getBots().isAllowed()).isFalse();
        assertThat(domination.getMatch().getOvertimeSeconds()).isZero();
        assertThat(domination.startLevel()).isEqualTo(1);
        assertThat(domination.respawnDelaySeconds()).isZero();
        ModeRules war = DATA.mode(Mode.GUILD_WAR);
        assertThat(Mode.GUILD_WAR.isClosed() && war.isMatch() && war.hasTeams() && !Mode.DOMINATION.isClosed()).isTrue();
        assertThat(war.getMatch().getTimeLimitSeconds()).isEqualTo(600);
        assertThat(war.getMatch().getOvertimeSeconds()).isEqualTo(120);
        assertThat(war.getGuildMatch().getWarmUpSeconds()).isEqualTo(30);
        assertThat(war.startLevel()).isEqualTo(15);
        assertThat(war.respawnDelaySeconds()).isEqualTo(5);
        assertThat(war.getKills().getPerPlayer() * 5).as("5 v 5: first to 30 kills").isEqualTo(30);
        assertThat(war.getTeams().getSeatsPerTeam()).as("10 v 10").isEqualTo(10);
        assertThat(war.getBots().isAllowed()).isFalse();
        assertThat(war.getClash()).isNull();
        assertThat(war.getDomination().getDominators()).as("the DOMINATION rule set (D183): west, centre, east, as far from both bases")
                .extracting(ModeRules.Dominator::getName).containsExactly("W", "C", "E");
        for (ModeRules.Dominator d : war.getDomination().getDominators()) {
            assertThat(d.getX()).isEqualTo(-d.getZ());
        }
        assertThat(war.getDomination().getHoldAllSeconds()).isEqualTo(60);
        ModeRules clash = DATA.mode(Mode.GUILD_CLASH);
        assertThat(Mode.GUILD_CLASH.isClosed() && clash.isMatch() && !clash.getBots().isAllowed()).isTrue();
        assertThat(clash.getTeams().count()).as("up to 4 guilds").isEqualTo(4);
        assertThat(clash.getTeams().getSeatsPerTeam()).as("5 a guild").isEqualTo(5);
        assertThat(clash.getDomination().getDominators()).as("one in the centre").extracting(ModeRules.Dominator::getName)
                .containsExactly("C");
        assertThat(clash.getDomination().getHoldAllSeconds()).as("holding gives points, it doesn't end the match").isZero();
        assertThat(clash.getClash().getGoal()).isEqualTo(100);
        assertThat(clash.getMatch().getOvertimeSeconds()).isZero();
        assertThat(clash.getKills()).isNull();
        assertThat(clash.startLevel()).isEqualTo(15);
        assertThat(Mode.GUILD_CLASH.fewestSides()).as("3 guilds after a wait").isEqualTo(3);
        assertThat(Mode.GUILD_WAR.fewestSides()).isEqualTo(2);
        assertThat(Mode.TEAMS4.fewestSides()).as("no lineup").isZero();
        assertThat(DATA.getBuffs()).extracting(Buff::getId).containsExactly("FRENZY", "AGILITY", "PROTECTION", "MEDICATION");
        assertThat(DATA.getShapes()).extracting(ShapeType::getId).containsExactly("CUBE", "PYRAMID", "ICOSPHERE");
        assertThat(DATA.getBotNames()).hasSizeGreaterThanOrEqualTo(50);
        assertThat(DATA.buff(255)).isEmpty();
        assertThat(DATA.shape(2).map(ShapeType::getId)).hasValue("ICOSPHERE");
    }

    @Test
    void theTreeOfClasses() {
        TankClasses tree = DATA.getClasses();

        for (int tier = 0; tier <= TankClasses.MAX_TIER; tier++) {
            int wanted = tier;
            assertThat(tree.all().stream().filter(c -> c.getTier() == wanted)).as("tier " + tier).hasSize(new int[] {1, 4, 10, 16}[tier]);
        }
        assertThat(tree.children(tree.root())).extracting(TankClass::getId)
                .containsExactly("DoubleCanon", "FlankCanon", "MachineGun", "Sniper");
        assertThat(tree.find("HexaCanon").map(TankClass::getParent)).as("a typing mistake in the client").hasValue("DoubleFlankCanon");
        assertThat(tree.find("NoSuchClass")).isEmpty();
        assertThat(tree.ofIndex(2).map(TankClass::getId)).hasValue("TripleCanon");
        assertThat(tree.ofIndex(31)).isEmpty();
    }

    @Test
    void theClassesHaveTheValuesOfTheClient() throws IOException {
        JsonNode client = JSON.readTree(CLIENT.resolve("tank-classes.json").toFile()).get("classes");
        assertThat(DATA.getClasses().all()).hasSize(client.size());

        for (JsonNode expected : client) {
            String id = expected.get("id").asText();
            TankClass actual = DATA.getClasses().find(id).orElseThrow(() -> new AssertionError("no class " + id));
            // The parent comes from the folder tree: the parent field of HexaCanon is broken ("s") in the client.
            String parent = expected.get("folderParent").asText();

            assertThat(actual.getName()).as(id).isEqualTo(expected.get("title").asText());
            assertThat(actual.getTier()).as(id).isEqualTo(expected.get("tier").asInt());
            assertThat(actual.getParent()).as(id).isEqualTo(parent.isEmpty() ? null : parent);
            assertThat(actual.getCannon()).as(id)
                    .isEqualTo("MOB_GENERATING_CANNONS".equals(expected.get("cannonType").asText()) ? Cannon.DRONES : Cannon.BULLETS);
            if (actual.getDrones() != null) {
                assertThat(actual.getDrones().getShape().name()).as(id).isEqualTo(expected.get("mobType").asText());
            }
            for (Stat stat : Stat.values()) {
                assertThat(actual.getBase().get(stat)).as(id + " base " + stat).isEqualTo(expected.get("base").get(stat.jsonName()).asDouble());
                assertThat(actual.getPerPoint().get(stat)).as(id + " perPoint " + stat)
                        .isEqualTo(expected.get("perPoint").get(stat.jsonName()).asDouble());
            }
            assertThat(actual.getRecoil()).as(id).isEqualTo(expected.get("shootForce").asDouble());
            assertThat(actual.getFov()).as(id).isEqualTo(expected.get("fov").asDouble());
            assertThat(actual.getBarrels()).as(id).hasSize(expected.get("barrels").size());
            for (int i = 0; i < actual.getBarrels().size(); i++) {
                JsonNode barrel = expected.get("barrels").get(i);
                assertThat(actual.getBarrels().get(i)).as(id + " barrel " + i).isEqualTo(new Barrel(barrel.get("x").asDouble(),
                        barrel.get("z").asDouble(), barrel.get("angle").asDouble(), barrel.get("bulletScale").asDouble()));
            }
        }
    }

    @Test
    void theBuffsAndShapesHaveTheValuesOfTheClient() throws IOException {
        JsonNode client = JSON.readTree(CLIENT.resolve("game-data.json").toFile());

        for (JsonNode expected : client.get("buffs")) {
            Buff actual = DATA.buff(expected.get("id").asInt()).orElseThrow(AssertionError::new);
            assertThat(actual.getName()).isEqualTo(expected.get("title").asText());
            for (Stat stat : Stat.values()) {
                JsonNode value = expected.get(stat.jsonName());
                assertThat(actual.getBonus().get(stat)).as(actual.getId() + " " + stat).isEqualTo(value == null ? 0 : value.asDouble());
            }
        }
        for (JsonNode expected : client.get("shapes")) {
            ShapeType actual = DATA.shape(expected.get("id").asInt()).orElseThrow(AssertionError::new);
            assertThat(actual.getName()).isEqualTo(expected.get("name").asText());
            assertThat(actual.getHealth()).isEqualTo(expected.get("health").asDouble());
            assertThat(actual.getExp()).isEqualTo(expected.get("exp").asDouble());
            assertThat(actual.getShare()).isEqualTo(expected.get("probability").asDouble());
            assertThat(actual.getSize()).isEqualTo(expected.get("boxSize").get(0).asDouble());
        }
    }

    @Test
    void theExpTableSkillPointsAndSizeAreTheClients() throws IOException {
        JsonNode client = JSON.readTree(CLIENT.resolve("game-data.json").toFile()).get("progression").get("levels");
        Levels levels = DATA.getBattle().getLevels();
        assertThat(levels.getMax()).isEqualTo(client.size());

        for (JsonNode expected : client) {
            int level = expected.get("level").asInt();
            // the client values are rounded to 0.1 and 0.001
            assertThat(levels.totalExp(level)).as("exp of level %d", level).isCloseTo(expected.get("totalExp").asDouble(), within(0.0501));
            assertThat(levels.skillPointsAt(level)).as("skill points at level %d", level).isEqualTo(expected.get("skillPoints").asInt());
            assertThat(DATA.getBattle().getTank().scale(level)).as("scale at level %d", level)
                    .isCloseTo(expected.get("scale").asDouble(), within(0.0005));
        }
        assertThat(levels.totalExp(10)).isCloseTo(250, within(1e-9));
        assertThat(levels.totalExp(70)).isCloseTo(60_000, within(1e-6));
        assertThat(levels.skillPointsAt(70)).isEqualTo(60);
    }

    @Test
    void theLevelOfAnAmountOfExp() {
        Levels levels = DATA.getBattle().getLevels();

        assertThat(levels.levelFor(0)).isEqualTo(1);
        assertThat(levels.levelFor(levels.totalExp(30))).isEqualTo(30);
        assertThat(levels.levelFor(levels.totalExp(30) - 0.01)).isEqualTo(29);
        assertThat(levels.levelFor(1e9)).isEqualTo(70);
    }

    @Test
    void aRespawnStartsAtHalfTheLevel() {
        Levels levels = DATA.getBattle().getLevels();

        assertThat(levels.respawnLevel(1)).isEqualTo(1);
        assertThat(levels.respawnLevel(2)).isEqualTo(1);
        assertThat(levels.respawnLevel(10)).isEqualTo(4);
        assertThat(levels.respawnLevel(30)).isEqualTo(14);
        assertThat(levels.respawnLevel(31)).isEqualTo(15);
        assertThat(levels.respawnLevel(70)).isEqualTo(34);
    }

    @Test
    void choicesOfClassAndBuff() {
        Levels levels = DATA.getBattle().getLevels();

        assertThat(levels.classChoiceLevel(1)).isEqualTo(15);
        assertThat(levels.classChoiceLevel(2)).isEqualTo(30);
        assertThat(levels.classChoiceLevel(3)).isEqualTo(45);
        assertThat(levels.getBuffLevel()).isEqualTo(60);
        assertThat(levels.getMaxPointsPerStat()).isEqualTo(10);
    }

    @Test
    void movementAndBullets() {
        BattleRules battle = DATA.getBattle();
        double slowing = battle.getBullets().getExtraStartSpeed() / battle.getBullets().getSlowDown();

        // 0.88 kept per physics step of 0.06 s → 0.899 per tick of 0.05 s
        assertThat(battle.getMovement().keptAfter(0.05)).isCloseTo(0.899, within(0.0005));
        // Simple: Bullet Speed 9, starts at 19 u/s, at 9 u/s after 0.83 s
        assertThat(battle.getBullets().distance(9, 0)).isZero();
        assertThat(battle.getBullets().distance(9, slowing)).isCloseTo(19 * slowing - 6 * slowing * slowing, within(1e-9));
        assertThat(battle.getBullets().distance(9, 5)).isCloseTo(45 + 25.0 / 6, within(1e-9));
        assertThat(battle.getTank().scale(1)).isEqualTo(0.5);
        assertThat(battle.getTank().scale(70)).isEqualTo(1);
    }

    @Test
    void freeForAll() {
        ModeRules ffa = DATA.mode(Mode.FFA);

        assertThat(ffa.getMapHalfSize()).isEqualTo(200);
        assertThat(ffa.getTankBorder()).isEqualTo(199);
        assertThat(ffa.getSeats()).isEqualTo(20);
        assertThat(ffa.isRespawn()).isTrue();
    }
}
