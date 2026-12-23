package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.tanio.player.liveops.application.QuestDefService;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Quests (liveops.md §2, D160): the daily set, progress from lives, claims, overall chains, and the admin's quests. */
class QuestApiTest extends ApiTest {

    private static final AtomicInteger NEXT_CODE = new AtomicInteger();

    @Autowired
    QuestDefService quests;

    /**
     * With 20 per day every daily quest of the pool is drawn: the 12 of seed.sql and the few of a test. Other tests move the shared
     * clock, so a test that would start in the last minutes of a game day starts in the next one: its set must stay for the test.
     */
    @BeforeEach
    void everyDailyQuestAndNotAtMidnight() throws Exception {
        setting("quest.daily-count", 20);
        Instant now = clock.instant();
        Duration toMidnight = Duration.between(now, today().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant());
        if (toMidnight.compareTo(Duration.ofMinutes(5)) < 0) {
            clock.goForward(toMidnight.plusSeconds(1));
        }
    }

    /** A quest of one test would be drawn in the next ones. */
    @AfterEach
    void switchOffTestQuests() throws Exception {
        db.update("UPDATE quest_def SET enabled = FALSE WHERE code LIKE 'T\\_%'");
        quests.readAgain();
        setting("quest.daily-count", 5);
    }

    @Test
    void theDailySetIsDrawnOnceAndStaysForTheDay() throws Exception {
        long quest = newQuest("DAILY", "KILL_PLAYERS", null, 5, "{'blue': 30, 'exp': 100}");
        long account = newPlayer(30, 0, 0);
        JsonNode first = get(account, "/me/quests").getBody();
        assertThat(first.get("day").asText()).isEqualTo(today().toString());
        assertThat(first.get("resetsAt").asText()).isEqualTo(today().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toString());
        int pool = dailyPool(30);
        assertThat(codes(first.get("daily"))).as("12 of seed.sql and the new one").hasSize(pool).contains(code(quest));
        assertThat(first.at("/daily/0/code").asText()).as("in the order of sort").isEqualTo("D_KILL_10");
        assertThat(first.at("/daily/0/title").asText()).isEqualTo("Destroy 10 tanks");
        assertThat(get(account, "/me/quests?lang=ko").getBody().at("/daily/0/title").asText()).isEqualTo("탱크 10대 파괴");

        switchOff(quest);
        assertThat(codes(get(account, "/me/quests").getBody().get("daily"))).as("the set stays for the day").hasSize(pool).contains(code(quest));
        assertThat(count("player_quest WHERE account_id = ? AND period_key = ?", account, today().toString())).isEqualTo(pool);
        assertThat(claim(account, quest).errorCode()).as("in the set, but not done").isEqualTo("QUEST_NOT_DONE");

        long other = newPlayer(30, 0, 0);
        assertThat(codes(get(other, "/me/quests").getBody().get("daily"))).as("the switched-off one is never drawn").hasSize(pool - 1)
                .doesNotContain(code(quest));
        assertThat(claim(other, quest).errorCode()).as("not in this player's set").isEqualTo("QUEST_NOT_FOUND");
        setting("quest.daily-count", 2);
        assertThat(get(newPlayer(30, 0, 0), "/me/quests").getBody().get("daily")).as("2 by weight").hasSize(2);
        setting("quest.daily-count", 20);
        long low = newPlayer(1, 0, 0);
        assertThat(codes(get(low, "/me/quests").getBody().get("daily"))).as("only the quests of level 1").isEqualTo(db.queryForList(
                "SELECT code FROM quest_def WHERE kind = 'DAILY' AND enabled AND min_player_level <= 1 ORDER BY sort, id", String.class));
    }

    @Test
    void aVipGetsMoreDailyQuestsAndMoreGems() throws Exception {
        setting("quest.daily-count", 3);
        long account = newPlayer(30, 0, 0);
        db.update("UPDATE player SET vip_level = 4 WHERE account_id = ?", account);
        JsonNode list = get(account, "/me/quests").getBody();
        assertThat(list.get("daily")).as("3 + 2 for VIP 4").hasSize(5);
        assertThat(list.at("/daily/0/reward/blue").asInt()).as("30 + 50 %").isEqualTo(45);
        assertThat(list.at("/daily/0/reward/exp").asInt()).as("only gems get the bonus").isEqualTo(100);

        long kills = db.queryForObject("SELECT id FROM quest_def WHERE code = ?", Long.class, list.at("/daily/0/code").asText());
        db.update("UPDATE player_quest SET progress = 1, completed_at = NOW(3) WHERE account_id = ? AND quest_id = ?", account, kills);
        assertThat(claim(account, kills).text("received.blue")).as("the bonus is paid too").isEqualTo("45");
    }

    @Test
    void livesFillTheQuestsOfTheirModeAndAClaimPaysOnce() throws Exception {
        long kills = newQuest("DAILY", "KILL_PLAYERS", "FFA", 5, "{'blue': 30, 'exp': 100}");
        long minutes = newQuest("DAILY", "PLAY_MINUTES", null, 2, "{'blue': 30}");
        long level = newQuest("DAILY", "REACH_BATTLE_LEVEL", null, 25, "{'blue': 30}");
        long equipment = newQuest("DAILY", "USE_EQUIPMENT", null, 3, "{'blue': 30}");
        long account = newPlayer(30, 0, 0);

        String first = life(account, "FFA", 2, 1, 90, 20, "{'MINE': 1, 'SCOPE': 1}");
        events(first, first);
        assertThat(count("player_quest WHERE account_id = ? AND period_key = ?", account, today().toString()))
                .as("the first result of the day draws the set").isEqualTo(dailyPool(30));
        JsonNode list = get(account, "/me/quests").getBody();
        assertThat(progress(list, kills)).as("2 kills + 1 bot, once although the event came twice").isEqualTo(3);
        assertThat(progress(list, minutes)).as("90 seconds").isEqualTo(1);
        assertThat(progress(list, level)).isEqualTo(20);
        assertThat(progress(list, equipment)).isEqualTo(2);

        events(life(account, "GUILD_WAR", 9, 0, 600, 30, null).replace("'endReason'", "'friendly': true, 'endReason'"));
        list = get(account, "/me/quests").getBody();
        assertThat(progress(list, minutes)).as("a challenge counts for no quest").isEqualTo(1);
        assertThat(progress(list, level)).isEqualTo(20);

        events(life(account, "TEAMS2", 9, 0, 60, 30, null));
        list = get(account, "/me/quests").getBody();
        assertThat(progress(list, kills)).as("another mode").isEqualTo(3);
        assertThat(progress(list, minutes)).as("every mode").isEqualTo(2);
        assertThat(progress(list, level)).as("the highest, not above the target").isEqualTo(25);
        assertThat(quest(list, minutes).get("completedAt").isNull()).isFalse();

        assertThat(claim(account, kills).errorCode()).isEqualTo("QUEST_NOT_DONE");
        events(life(account, "FFA", 4, 0, 0, 1, null));
        assertThat(progress(get(account, "/me/quests").getBody(), kills)).as("never above the target").isEqualTo(5);

        Answer claim = claim(account, kills);
        assertThat(claim.getStatus()).isEqualTo(200);
        assertThat(claim.text("received.blue")).isEqualTo("30");
        assertThat(claim.text("received.exp")).isEqualTo("100");
        assertThat(claim.text("wallet.blue")).isEqualTo("30");
        assertThat(claim(account, kills).errorCode()).isEqualTo("QUEST_CLAIMED");
        assertThat(count("wallet_tx WHERE account_id = ? AND reason = 'QUEST' AND ref_id = ?", account, kills + ":" + today()))
                .isEqualTo(1);
        assertThat(quest(get(account, "/me/quests").getBody(), kills).get("claimedAt").isNull()).as("still in the list").isFalse();
        assertThat(claim(account, 999_999).errorCode()).isEqualTo("QUEST_NOT_FOUND");

        events(life(account, "FFA", 0, 0, 0, 25, null, clock.instant().plusSeconds(30)));
        assertThat(quest(get(account, "/me/quests").getBody(), level).get("completedAt").isNull())
                .as("a game-server's clock a moment ahead: today").isFalse();
    }

    @Test
    void parallelRequestsDrawOneSetAndAClaimPaysOnce() throws Exception {
        long account = newPlayer(30, 0, 0);
        List<Answer> reads = parallel(4, i -> () -> i == 0 ? events(life(account, "FFA", 10, 0, 60, 10, null)) : get(account, "/me/quests"));
        assertThat(reads).allMatch(answer -> answer.getStatus() == 200);
        assertThat(count("player_quest WHERE account_id = ? AND period_key = ?", account, today().toString())).isEqualTo(dailyPool(30));

        long kills = db.queryForObject("SELECT id FROM quest_def WHERE code = 'D_KILL_10'", Long.class);
        long expBefore = player("exp", account);
        List<Answer> claims = parallel(6, i -> () -> claim(account, kills));
        assertThat(claims.stream().filter(answer -> answer.getStatus() == 200).count()).isEqualTo(1);
        assertThat(claims.stream().filter(answer -> "QUEST_CLAIMED".equals(answer.errorCode())).count()).isEqualTo(5);
        assertThat(wallet(account)).isEqualTo("[30, 0]");
        assertThat(player("exp", account)).as("the exp once").isEqualTo(expBefore + 100);
    }

    @Test
    void aRepeatedClaimWithTheSameKeyGetsTheFirstAnswer() throws Exception {
        long account = newPlayer(30, 0, 0);
        events(life(account, "FFA", 10, 0, 60, 10, null));
        long kills = db.queryForObject("SELECT id FROM quest_def WHERE code = 'D_KILL_10'", Long.class);
        Answer first = post(account, "/me/quests/" + kills + "/claim", "claim-key-0001", "{}");
        Answer again = post(account, "/me/quests/" + kills + "/claim", "claim-key-0001", "{}");
        assertThat(again.getStatus()).isEqualTo(200);
        assertThat(again.getBody()).isEqualTo(first.getBody());
        assertThat(wallet(account)).isEqualTo("[30, 0]");
        assertThat(post(account, "/me/quests/" + (kills + 1) + "/claim", "claim-key-0001", "{}").errorCode())
                .isEqualTo("IDEMPOTENCY_KEY_REUSED");
    }

    @Test
    void aLateLifeCountsForTheDayOnWhichItEnded() throws Exception {
        long kills = newQuest("DAILY", "KILL_PLAYERS", null, 50, "{'blue': 30}");
        long account = newPlayer(30, 0, 0);
        get(account, "/me/quests");
        String yesterday = today().minusDays(1).toString();
        db.update("INSERT INTO player_quest (account_id, period_key, quest_id, progress) VALUES (?, ?, ?, 0)", account, yesterday, kills);

        events(life(account, "FFA", 4, 0, 60, 10, null, clock.instant().minusSeconds(24 * 3600)));
        assertThat(db.queryForObject("SELECT progress FROM player_quest WHERE account_id = ? AND period_key = ? AND quest_id = ?",
                Long.class, account, yesterday, kills)).isEqualTo(4);
        assertThat(progress(get(account, "/me/quests").getBody(), kills)).as("today's row").isZero();
        assertThat(count("player_quest WHERE account_id = ? AND period_key = ?", account, today().minusDays(2).toString()))
                .as("no set is drawn for an earlier day").isZero();
        events(life(account, "FFA", 1, 0, 60, 10, null, clock.instant().minusSeconds(2 * 24 * 3600)));
        assertThat(count("player_quest WHERE account_id = ? AND period_key = ?", account, today().minusDays(2).toString())).isZero();
    }

    @Test
    void aDailyQuestOfYesterdayIsGone() throws Exception {
        long kills = newQuest("DAILY", "KILL_PLAYERS", null, 50, "{'blue': 30}");
        long account = newPlayer(30, 0, 0);
        get(account, "/me/quests");
        db.update("INSERT INTO player_quest (account_id, period_key, quest_id, progress, completed_at) VALUES (?, ?, ?, 50, NOW(3))",
                account, today().minusDays(1).toString(), kills);
        assertThat(claim(account, kills).errorCode()).as("today's row isn't done").isEqualTo("QUEST_NOT_DONE");
        assertThat(wallet(account)).isEqualTo("[0, 0]");
    }

    @Test
    void qualifiedFinalLivesOfMatchesFillTheMatchQuests() throws Exception {
        long play = newQuest("OVERALL", "PLAY_MATCHES", "DOMINATION", 5, "{'blue': 30}");
        long win = newQuest("OVERALL", "WIN_MATCHES", null, 5, "{'blue': 30}");
        long account = newPlayer(30, 0, 0);

        events(finalLife(account, true, true), finalLife(account, true, false), finalLife(account, true, null),
                finalLife(account, false, true), life(account, "FFA", 2, 1, 90, 20, null));
        JsonNode list = get(account, "/me/quests").getBody();
        assertThat(progress(list, "overall", play)).as("won, lost, a draw; not the one that didn't qualify").isEqualTo(3);
        assertThat(progress(list, "overall", win)).isEqualTo(1);
    }

    @Test
    void anOverallChainOpensOneQuestAfterTheOther() throws Exception {
        long first = newQuest("OVERALL", "DESTROY_SHAPES", null, 30, "{'blue': 100}");
        long second = newQuest("OVERALL", "DESTROY_SHAPES", null, 50, "{'blue': 200}", "'prevQuestId': " + first);
        long account = newPlayer(30, 0, 0);
        assertThat(ids(get(account, "/me/quests").getBody().get("overall"))).contains(first).doesNotContain(second);

        events(life(account, "FFA", 0, 0, 60, 10, null, 40));
        JsonNode list = get(account, "/me/quests").getBody();
        assertThat(progress(list, "overall", first)).isEqualTo(30);
        assertThat(ids(list.get("overall"))).as("open, but this life counted only for the first").contains(second);
        assertThat(progress(list, "overall", second)).isZero();

        events(life(account, "FFA", 0, 0, 60, 10, null, 20));
        assertThat(progress(get(account, "/me/quests").getBody(), "overall", second)).isEqualTo(20);
        assertThat(claim(account, second).errorCode()).isEqualTo("QUEST_NOT_DONE");
        assertThat(claim(account, first).text("received.blue")).isEqualTo("100");
        assertThat(ids(get(account, "/me/quests").getBody().get("overall"))).as("claimed").doesNotContain(first).contains(second);
        assertThat(count("wallet_tx WHERE account_id = ? AND reason = 'QUEST' AND ref_id = ?", account, first + ":-")).isEqualTo(1);

        switchOff(second);
        assertThat(ids(get(account, "/me/quests").getBody().get("overall"))).as("switched off").doesNotContain(second);
        assertThat(claim(account, second).errorCode()).isEqualTo("QUEST_NOT_FOUND");
    }

    @Test
    void theLevelAndTheLoginDaysCountAtOnce() throws Exception {
        long account = newPlayer(30, 0, 0);
        JsonNode overall = get(account, "/me/quests").getBody().get("overall");
        assertThat(codes(overall)).as("the chain of levels went on to 50").contains("O_LEVEL_10", "O_LEVEL_25", "O_LEVEL_50", "O_LOGIN_7");
        assertThat(progress(overall, "O_LEVEL_50")).isEqualTo(30);
        assertThat(progress(overall, "O_LOGIN_7")).as("today").isEqualTo(1);
        assertThat(codes(overall)).doesNotContain("O_LOGIN_30");

        long level10 = db.queryForObject("SELECT id FROM quest_def WHERE code = 'O_LEVEL_10'", Long.class);
        Answer claim = claim(account, level10);
        assertThat(claim.text("received.blue")).isEqualTo("200");
        assertThat(claim.text("wallet.blue")).isEqualTo("200");

        long newbie = newPlayer(1, 0, 0);
        db.update("UPDATE player SET level = 12 WHERE account_id = ?", newbie);
        assertThat(claim(newbie, level10).text("received.blue")).as("a level from elsewhere counts at the claim").isEqualTo("200");
    }

    @Test
    void anOverallQuestWaitsForItsLevel() throws Exception {
        long quest = newQuest("OVERALL", "KILL_PLAYERS", null, 3, "{'blue': 30}", "'minPlayerLevel': 20");
        long low = newPlayer(10, 0, 0);
        events(life(low, "FFA", 5, 0, 60, 10, null));
        assertThat(ids(get(low, "/me/quests").getBody().get("overall"))).doesNotContain(quest);
        assertThat(claim(low, quest).errorCode()).isEqualTo("QUEST_NOT_FOUND");
        db.update("UPDATE player SET level = 20 WHERE account_id = ?", low);
        assertThat(progress(get(low, "/me/quests").getBody(), "overall", quest)).as("counts from now on").isZero();
    }

    @Test
    void aBannedPlayersLivesCountForNothing() throws Exception {
        long kills = newQuest("OVERALL", "KILL_PLAYERS", null, 50, "{'blue': 30}");
        long account = newPlayer(30, 0, 0);
        db.update("UPDATE player SET status = 'BANNED' WHERE account_id = ?", account);
        events(life(account, "FFA", 4, 0, 60, 10, null));
        assertThat(count("player_quest WHERE account_id = ?", account)).isZero();
        assertThat(get(account, "/me/quests").getStatus()).isEqualTo(403);
        assertThat(kills).isPositive();
    }

    @Test
    void theAdminWritesQuestsWhoseFixedPartStays() throws Exception {
        long id = newQuest("DAILY", "PLAY_MINUTES", "FFA", 30, "{'blue': 30, 'exp': 100}");
        JsonNode quest = adminQuest(id);
        assertThat(quest.get("mode").asText()).isEqualTo("FFA");
        assertThat(quest.get("reward").toString()).isEqualTo("{\"blue\":30,\"exp\":100}");

        ObjectNode changed = ((ObjectNode) quest.deepCopy()).put("weight", 50).put("minPlayerLevel", 3).put("reason", "only a test");
        changed.putObject("title").put("en", "Play a while").put("ko", "잠시 플레이");
        Answer answer = put(ADMIN, "/admin/player/quests/" + id, changed.toString());
        assertThat(answer.getStatus()).isEqualTo(200);
        assertThat(answer.text("weight")).isEqualTo("50");
        assertThat(answer.text("title.ko")).isEqualTo("잠시 플레이");
        assertThat(count("admin_audit WHERE action = 'QUEST_CHANGE' AND target_id = ?", Long.toString(id))).isEqualTo(1);

        Answer target = put(ADMIN, "/admin/player/quests/" + id, changed.deepCopy().put("target", 31).put("mode", (String) null).toString());
        assertThat(target.errorCode()).isEqualTo("QUEST_INVALID");
        assertThat(target.text("error.message")).startsWith("mode, target: can't change");
        ObjectNode reward = changed.deepCopy();
        reward.putObject("reward").put("blue", 31).put("exp", 100);
        assertThat(put(ADMIN, "/admin/player/quests/" + id, reward.toString()).text("error.message")).startsWith("reward: can't change");
        assertThat(put(ADMIN, "/admin/player/quests/999999", changed.toString()).errorCode()).isEqualTo("QUEST_NOT_FOUND");

        Answer list = get(ADMIN, "/admin/player/quests");
        assertThat(list.getBody().get(0).get("kind").asText()).isEqualTo("DAILY");
        assertThat(count("admin_audit WHERE action = 'QUEST_CREATE' AND target_id = ?", Long.toString(id))).isEqualTo(1);
    }

    @Test
    void theAdminCantWriteAQuestThatCantBeDone() throws Exception {
        String code = nextCode();
        assertThat(create(code, "DAILY", "PLAY_GUILD_MATCHES", null, 3, "{'blue': 30}", "").errorCode())
                .isEqualTo("QUEST_OBJECTIVE_NOT_READY");
        assertThat(create(code, "DAILY", "GUILD_WINS", null, 3, "{'blue': 30}", "").errorCode()).isEqualTo("QUEST_OBJECTIVE_NOT_READY");
        assertThat(invalid(code, "DAILY", "WIN_MATCHES", "FFA", 3, "{'blue': 30}", "")).contains("only in match modes");
        Answer mode = create(code, "DAILY", "KILL_PLAYERS", "GUILD_CLASH", 3, "{'blue': 30}", "");
        assertThat(mode.errorCode()).isEqualTo("QUEST_MODE_NOT_READY");
        assertThat(mode.text("error.message")).contains("[FFA, TEAMS2, TEAMS4, TAG, MAZE, DOMINATION, GUILD_WAR]");
        assertThat(create(code, "DAILY", "KILL_PLAYERS", "NOPE", 3, "{'blue': 30}", "").errorCode()).isEqualTo("QUEST_MODE_NOT_READY");
        assertThat(invalid(code, "DAILY", "LOGIN_DAYS", null, 3, "{'blue': 30}", "")).contains("only for overall quests");
        assertThat(invalid(code, "OVERALL", "REACH_PLAYER_LEVEL", "FFA", 3, "{'blue': 30}", "")).contains("only for overall quests");
        assertThat(invalid(code, "DAILY", "REACH_BATTLE_LEVEL", null, 71, "{'blue': 30}", "")).contains("highest battle level is 70");
        assertThat(invalid(code, "DAILY", "REACH_BATTLE_LEVEL", "GUILD_WAR", 20, "{'blue': 30}", "")).contains("starts every life");
        assertThat(invalid(code, "OVERALL", "REACH_PLAYER_LEVEL", null, 101, "{'blue': 30}", "")).contains("highest player level is 100");
        assertThat(invalid(code, "DAILY", "KILL_PLAYERS", null, 0, "{'blue': 30}", "")).contains("target");
        assertThat(invalid(code, "DAILY", "KILL_PLAYERS", null, 3, "{}", "")).contains("gives nothing");
        assertThat(invalid(code, "DAILY", "KILL_PLAYERS", null, 3, "{'blue': 0}", "")).contains("above 0");
        String skin = db.queryForObject("SELECT MIN(code) FROM item_def WHERE category = 'SKIN'", String.class);
        assertThat(invalid(code, "DAILY", "KILL_PLAYERS", null, 3, "{'items': [{'code': '" + skin + "', 'qty': 1}]}", ""))
                .contains("only equipment and exp boxes");
        assertThat(invalid("x", "DAILY", "KILL_PLAYERS", null, 3, "{'blue': 30}", "")).startsWith("code:");
        assertThat(invalid(code, "DAILY", "KILL_PLAYERS", null, 3, "{'blue': 30}", ", 'prevQuestId': 1")).contains("only overall quests");
        long daily = db.queryForObject("SELECT id FROM quest_def WHERE code = 'D_KILL_10'", Long.class);
        assertThat(invalid(code, "OVERALL", "KILL_PLAYERS", null, 3, "{'blue': 30}", ", 'prevQuestId': " + daily))
                .contains("no switched-on overall quest");
        assertThat(invalid(code, "DAILY", "PLAY_MINUTES", null, 1441, "{'blue': 30}", "")).contains("1440 minutes");
        assertThat(invalid(code, "DAILY", "KILL_PLAYERS", null, 3, "{'blue': 30}", ", 'minPlayerLevel': 101")).contains("highest player level");
        long off = newQuest("OVERALL", "KILL_PLAYERS", null, 3, "{'blue': 30}");
        switchOff(off);
        assertThat(invalid(code, "OVERALL", "KILL_PLAYERS", null, 3, "{'blue': 30}", ", 'prevQuestId': " + off)).contains("switched-on");
        Answer everyMode = create(code, "DAILY", "KILL_PLAYERS", "", 3, "{'blue': 30}", "");
        assertThat(everyMode.getStatus()).as("an empty mode is every mode").isEqualTo(200);
        assertThat(everyMode.getBody().get("mode").isNull()).isTrue();
        assertThat(create(code, "DAILY", "KILL_PLAYERS", null, 3, "{'blue': 30}", "").errorCode()).isEqualTo("QUEST_CODE_TAKEN");

        String body = "{'code': '" + nextCode() + "', 'kind': 'DAILY', 'title': {'en': 'x'}, 'objective': 'KILL_PLAYERS', 'target': 3,"
                + " 'reward': {'blue': 30}, 'minPlayerLevel': 1, 'weight': 10, 'sort': 0, 'reason': 'only a test'}";
        assertThat(post(ADMIN, "/admin/player/quests", body).errorCode()).as("enabled is missing").isEqualTo("VALIDATION_FAILED");
        assertThat(post(ADMIN, "/admin/player/quests", body.replace("'weight': 10", "'weight': 0, 'enabled': true")).text("error.message"))
                .contains("weight");
        assertThat(put(ADMIN, "/admin/player/settings/quest.daily-count", "{'value': 21, 'reason': 'only a test'}").errorCode())
                .isEqualTo("SETTING_WRONG_VALUE");
    }

    @Test
    void theAdminSeesThePlayersQuestsOfADay() throws Exception {
        long account = newPlayer(30, 0, 0);
        events(life(account, "FFA", 3, 0, 60, 10, null));
        JsonNode today = get(ADMIN, "/admin/player/players/" + account + "/quests").getBody();
        assertThat(today.get("daily")).hasSize(dailyPool(30));
        assertThat(today.at("/daily/0/reward/blue").asInt()).as("the quest's own reward").isEqualTo(30);
        assertThat(codes(today.get("overall"))).contains("O_KILL_100").doesNotContain("O_LEVEL_10");
        assertThat(progress(today.get("overall"), "O_KILL_100")).isEqualTo(3);
        JsonNode yesterday = get(ADMIN, "/admin/player/players/" + account + "/quests?day=" + today().minusDays(1)).getBody();
        assertThat(yesterday.get("daily")).isEmpty();
        assertThat(yesterday.get("overall")).hasSize(1);
        assertThat(get(ADMIN, "/admin/player/players/999999/quests").getStatus()).isEqualTo(404);
    }

    // ---------------------------------------------------------------- helpers

    private long newQuest(String kind, String objective, String mode, long target, String reward) throws Exception {
        return newQuest(kind, objective, mode, target, reward, null);
    }

    private long newQuest(String kind, String objective, String mode, long target, String reward, String more) throws Exception {
        Answer answer = create(nextCode(), kind, objective, mode, target, reward, more == null ? "" : ", " + more);
        assertThat(answer.getStatus()).as(answer.getBody().toString()).isEqualTo(200);
        return answer.getBody().get("id").asLong();
    }

    private Answer create(String code, String kind, String objective, String mode, long target, String reward, String more) throws Exception {
        return post(ADMIN, "/admin/player/quests", "{'code': '" + code + "', 'kind': '" + kind + "', 'title': {'en': 'A test quest'},"
                + " 'objective': '" + objective + "', 'mode': " + (mode == null ? "null" : "'" + mode + "'") + ", 'target': " + target
                + ", 'reward': " + reward + (more.contains("minPlayerLevel") ? "" : ", 'minPlayerLevel': 1") + ", 'weight': 10, 'sort': 1000,"
                + " 'enabled': true" + more + ", 'reason': 'only a test'}");
    }

    private String invalid(String code, String kind, String objective, String mode, long target, String reward, String more)
            throws Exception {
        Answer answer = create(code, kind, objective, mode, target, reward, more);
        assertThat(answer.errorCode()).as(answer.getBody().toString()).isEqualTo("QUEST_INVALID");
        return answer.text("error.message");
    }

    private static String nextCode() {
        return "T_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase() + NEXT_CODE.incrementAndGet();
    }

    private JsonNode adminQuest(long id) throws Exception {
        for (JsonNode quest : get(ADMIN, "/admin/player/quests").getBody()) {
            if (quest.get("id").asLong() == id) {
                return quest;
            }
        }
        throw new AssertionError("no quest " + id);
    }

    private String code(long id) {
        return db.queryForObject("SELECT code FROM quest_def WHERE id = ?", String.class, id);
    }

    private void switchOff(long id) throws Exception {
        ObjectNode quest = ((ObjectNode) adminQuest(id).deepCopy()).put("enabled", false).put("reason", "only a test");
        assertThat(put(ADMIN, "/admin/player/quests/" + id, quest.toString()).getStatus()).isEqualTo(200);
    }

    private Answer claim(long account, long quest) throws Exception {
        return post(account, "/me/quests/" + quest + "/claim", "{}");
    }

    private static List<String> codes(JsonNode list) {
        List<String> codes = new ArrayList<>();
        list.forEach(quest -> codes.add(quest.get("code").asText()));
        return codes;
    }

    private static List<Long> ids(JsonNode list) {
        List<Long> ids = new ArrayList<>();
        list.forEach(quest -> ids.add(quest.get("questId").asLong()));
        return ids;
    }

    private static JsonNode quest(JsonNode quests, long id) {
        for (JsonNode quest : quests.get("daily")) {
            if (quest.get("questId").asLong() == id) {
                return quest;
            }
        }
        throw new AssertionError("no daily quest " + id + " in " + quests);
    }

    private static long progress(JsonNode quests, long id) {
        return quest(quests, id).get("progress").asLong();
    }

    private static long progress(JsonNode quests, String list, long id) {
        for (JsonNode quest : quests.get(list)) {
            if (quest.get("questId").asLong() == id) {
                return quest.get("progress").asLong();
            }
        }
        throw new AssertionError("no quest " + id + " in " + list);
    }

    private static long progress(JsonNode list, String code) {
        for (JsonNode quest : list) {
            if (quest.get("code").asText().equals(code)) {
                return quest.get("progress").asLong();
            }
        }
        throw new AssertionError("no quest " + code);
    }

    /** The enabled daily quests up to this level: with 20 per day the whole set. */
    private int dailyPool(int level) {
        return count("quest_def WHERE kind = 'DAILY' AND enabled AND min_player_level <= ?", level);
    }

    private LocalDate today() {
        return clock.instant().atZone(ZoneOffset.UTC).toLocalDate();
    }

    private Answer events(String... events) throws Exception {
        return send(MockMvcRequestBuilders.post("/internal/events").header("X-Internal-Token", "test-token"),
                "{'events': [" + String.join(",", events) + "]}");
    }

    private String life(long account, String mode, int kills, int botKills, int activeSeconds, int maxLevel, String itemsUsed) {
        return life(account, mode, kills, botKills, activeSeconds, maxLevel, itemsUsed, clock.instant().minusSeconds(60));
    }

    private String life(long account, String mode, int kills, int botKills, int activeSeconds, int maxLevel, String itemsUsed, int shapes) {
        return life(account, mode, kills, botKills, activeSeconds, maxLevel, itemsUsed, clock.instant().minusSeconds(60), shapes);
    }

    private static String life(long account, String mode, int kills, int botKills, int activeSeconds, int maxLevel, String itemsUsed,
            Instant endedAt) {
        return life(account, mode, kills, botKills, activeSeconds, maxLevel, itemsUsed, endedAt, 0);
    }

    /** The final life of a Domination match (D171): qualified, won (null = a draw). */
    private String finalLife(long account, boolean qualified, Boolean won) {
        Instant endedAt = clock.instant().minusSeconds(60);
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': 'ResultRecorded', 'aggregateId': " + account + ", 'occurredAt': '"
                + endedAt + "', 'payload': {'mode': 'DOMINATION', 'endedAt': '" + endedAt + "', 'score': 100, 'earned': 100,"
                + " 'activeSeconds': 300, 'kills': 0, 'botKills': 0, 'shapes': 0, 'gems': 0, 'maxLevel': 10, 'endReason': 'MATCH_END',"
                + " 'qualified': " + qualified + ", 'won': " + won + "}}";
    }

    private static String life(long account, String mode, int kills, int botKills, int activeSeconds, int maxLevel, String itemsUsed,
            Instant endedAt, int shapes) {
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': 'ResultRecorded', 'aggregateId': " + account + ", 'occurredAt': '"
                + endedAt + "', 'payload': {'mode': '" + mode + "', 'endedAt': '" + endedAt + "', 'score': 100, 'earned': 100,"
                + " 'activeSeconds': " + activeSeconds + ", 'kills': " + kills + ", 'botKills': " + botKills + ", 'shapes': " + shapes
                + ", 'gems': 0, 'maxLevel': " + maxLevel + ", 'endReason': 'KILLED', 'itemsUsed': " + itemsUsed + "}}";
    }
}
