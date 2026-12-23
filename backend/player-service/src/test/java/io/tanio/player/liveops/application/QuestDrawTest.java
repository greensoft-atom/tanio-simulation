package io.tanio.player.liveops.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.data.Json;
import io.tanio.common.events.ResultRecorded;
import io.tanio.common.gamedata.Reward;
import io.tanio.player.liveops.domain.QuestDef;
import io.tanio.player.liveops.domain.QuestKind;
import io.tanio.player.liveops.domain.QuestObjective;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** The daily draw by weight (liveops.md §2.2) and what a life gives to each objective (D160). */
class QuestDrawTest {

    private static final Json JSON = new Json(new ObjectMapper());

    @Test
    void aDrawHasNoRepeatsAndKeepsTheOrderOfThePool() {
        List<Quest> pool = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            pool.add(quest("Q_" + i, 1 + i));
        }
        Random random = new Random(7);
        for (int round = 0; round < 200; round++) {
            List<Quest> drawn = QuestDraw.draw(pool, 4, random);
            assertThat(drawn).hasSize(4);
            assertThat(new HashSet<>(drawn)).hasSize(4);
            List<Integer> places = new ArrayList<>();
            drawn.forEach(quest -> places.add(pool.indexOf(quest)));
            List<Integer> sorted = new ArrayList<>(places);
            Collections.sort(sorted);
            assertThat(places).isEqualTo(sorted);
        }
        assertThat(QuestDraw.draw(pool, 20, random)).as("more wanted than there are: all").isEqualTo(pool);
        assertThat(QuestDraw.draw(pool, 0, random)).isEmpty();
    }

    @Test
    void aHeavierQuestIsDrawnMoreOften() {
        Quest light = quest("LIGHT", 1);
        Quest heavy = quest("HEAVY", 9);
        List<Quest> pool = new ArrayList<>();
        pool.add(light);
        pool.add(heavy);
        Map<String, Integer> counts = new HashMap<>();
        Random random = new Random(11);
        for (int i = 0; i < 10_000; i++) {
            counts.merge(QuestDraw.draw(pool, 1, random).get(0).getDef().getCode(), 1, Integer::sum);
        }
        assertThat(counts.get("HEAVY")).as("about 9 of 10").isBetween(8_700, 9_300);
    }

    @Test
    void whatALifeGivesToEachObjective() {
        Map<String, Integer> used = new HashMap<>();
        used.put("MINE", 2);
        used.put("SCOPE", 1);
        ResultRecorded life = new ResultRecorded("FFA", Instant.now(), 5000, 1200, 150, 3, 2, 40, 7, 25, "KILLED", used, null, null, null,
                null);
        assertThat(QuestService.amount(QuestObjective.KILL_PLAYERS, life)).as("players and bots").isEqualTo(5);
        assertThat(QuestService.amount(QuestObjective.DESTROY_SHAPES, life)).isEqualTo(40);
        assertThat(QuestService.amount(QuestObjective.PLAY_MINUTES, life)).as("seconds").isEqualTo(150);
        assertThat(QuestService.amount(QuestObjective.EARN_SCORE, life)).as("earned, not the score").isEqualTo(1200);
        assertThat(QuestService.amount(QuestObjective.COLLECT_GEMS, life)).isEqualTo(7);
        assertThat(QuestService.amount(QuestObjective.USE_EQUIPMENT, life)).isEqualTo(3);
        assertThat(QuestService.amount(QuestObjective.REACH_BATTLE_LEVEL, life)).isEqualTo(25);
        assertThat(QuestService.amount(QuestObjective.LOGIN_DAYS, life)).isZero();
        ResultRecorded old = new ResultRecorded("FFA", Instant.now(), 0, 0, 0, 0, 0, 0, 0, 1, "KILLED", null, null, null, null, null);
        assertThat(QuestService.amount(QuestObjective.USE_EQUIPMENT, old)).as("an event of an older version").isZero();
        assertThat(QuestService.amount(QuestObjective.PLAY_MATCHES, life)).as("not a final life").isZero();
        assertThat(QuestService.amount(QuestObjective.WIN_MATCHES, life)).isZero();
        ResultRecorded guildWar = new ResultRecorded("GUILD_WAR", Instant.now(), 9000, 600, 150, 3, 0, 0, 0, 25, "KILLED", null, null,
                null, null, null);
        assertThat(QuestService.amount(QuestObjective.REACH_BATTLE_LEVEL, guildWar)).as("every life starts at level 15").isZero();
        assertThat(QuestService.amount(QuestObjective.KILL_PLAYERS, guildWar)).isEqualTo(3);
    }

    @Test
    void onlyAQualifiedFinalLifeCountsForTheMatchObjectives() {
        assertThat(QuestService.amount(QuestObjective.PLAY_MATCHES, finalLife(true, true))).isEqualTo(1);
        assertThat(QuestService.amount(QuestObjective.WIN_MATCHES, finalLife(true, true))).isEqualTo(1);
        assertThat(QuestService.amount(QuestObjective.PLAY_MATCHES, finalLife(true, false))).as("lost").isEqualTo(1);
        assertThat(QuestService.amount(QuestObjective.WIN_MATCHES, finalLife(true, false))).isZero();
        assertThat(QuestService.amount(QuestObjective.PLAY_MATCHES, finalLife(true, null))).as("a draw").isEqualTo(1);
        assertThat(QuestService.amount(QuestObjective.WIN_MATCHES, finalLife(true, null))).isZero();
        assertThat(QuestService.amount(QuestObjective.PLAY_MATCHES, finalLife(false, true))).as("not qualified").isZero();
        assertThat(QuestService.amount(QuestObjective.WIN_MATCHES, finalLife(false, true))).isZero();
        assertThat(QuestService.amount(QuestObjective.KILL_PLAYERS, finalLife(true, true))).as("an empty final life").isZero();
    }

    /** The empty final life of a player who was dead at the end of the match. */
    private static ResultRecorded finalLife(boolean qualified, Boolean won) {
        return new ResultRecorded("DOMINATION", Instant.now(), 0, 0, 0, 0, 0, 0, 0, 0, "MATCH_END", null, null, qualified, won, null);
    }

    private static Quest quest(String code, int weight) {
        QuestDef def = QuestDef.of(code, QuestKind.DAILY, QuestObjective.KILL_PLAYERS, null, 10, Reward.gems(30, 0), null, JSON);
        def.change(Collections.singletonMap("en", code), 1, weight, 0, true, JSON);
        return Quest.of(def, JSON);
    }
}
