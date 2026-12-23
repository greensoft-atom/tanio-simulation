package io.tanio.lobby.contest.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.lobby.guild.application.GuildSettings;
import org.junit.jupiter.api.Test;

/** The rules of a points event (guild-battles.md §5.2, D185): the points of a life, the format, and what is refused. */
class PointsRulesTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void aLifeGetsKillsAWinAndWholeThousandsOfScore() throws Exception {
        PointsRules rules = read("{'modes': ['DOMINATION', 'TEAMS2', 'DOMINATION'], 'perKill': 10, 'perWin': 50, 'perThousandScore': 3}");
        assertThat(rules.getModes()).as("each mode once").containsExactly("DOMINATION", "TEAMS2");
        assertThat(rules.getTopMembers()).as("the default").isEqualTo(10);
        assertThat(rules.pointsOf(4, true, 2999)).isEqualTo(40 + 50 + 6);
        assertThat(rules.pointsOf(0, false, 999)).isZero();
        assertThat(rules.pointsOf(-3, false, -5000)).as("never below 0").isZero();
        assertThat(rules.counts("TEAMS2")).isTrue();
        assertThat(rules.counts("FFA")).isFalse();
        assertThat(PointsRules.read(rules.toJson())).as("the saved form reads back the same").isEqualTo(rules);
        PointsRules most = read("{'modes': ['TAG'], 'perKill': 10000, 'perThousandScore': 10000, 'topMembers': 50}");
        assertThat(most.pointsOf(Integer.MAX_VALUE, false, 0)).as("at most a billion a life").isEqualTo(PointsRules.MAX_LIFE_POINTS);
        assertThat(most.pointsOf(0, false, Long.MAX_VALUE)).as("no overflow").isEqualTo(PointsRules.MAX_LIFE_POINTS);
        assertThat(most.pointsOf(100, true, 50_000)).isEqualTo(1_000_000 + 500_000);
    }

    @Test
    void theModesAreThoseOfTheGuildExp() {
        assertThat(PointsRules.MODES).containsExactly(GuildSettings.EXP_MODES);
    }

    @Test
    void wrongRulesAreRefusedWithTheirPart() {
        refused("[]", "an object");
        refused("{'perKill': 1}", "rules.modes: a list");
        refused("{'modes': []}", "rules.modes: a list");
        refused("{'modes': ['FFA'], 'perKill': 1}", "rules.modes: only");
        refused("{'modes': [7], 'perKill': 1}", "rules.modes: only");
        refused("{'modes': ['TAG'], 'perKill': 10001}", "rules.perKill");
        refused("{'modes': ['TAG'], 'perWin': -1}", "rules.perWin");
        refused("{'modes': ['TAG'], 'perKill': 1.5}", "rules.perKill");
        refused("{'modes': ['TAG'], 'perKill': '5'}", "rules.perKill");
        refused("{'modes': ['TAG']}", "all 0");
        refused("{'modes': ['TAG'], 'perKill': 1, 'topMembers': 0}", "rules.topMembers");
        refused("{'modes': ['TAG'], 'perKill': 1, 'topMembers': 51}", "rules.topMembers");
        refused("{'modes': ['TAG'], 'perKill': 1, 'bonus': 5}", "'bonus' isn't known");
    }

    private static void refused(String json, String message) {
        assertThatThrownBy(() -> read(json)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining(message);
    }

    private static PointsRules read(String json) throws Exception {
        JsonNode tree = JSON.readTree(json.replace('\'', '"'));
        return PointsRules.read(tree);
    }
}
