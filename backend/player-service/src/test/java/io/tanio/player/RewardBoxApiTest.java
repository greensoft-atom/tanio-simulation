package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Reward boxes (liveops.md §3, D159): daily login, birthday, campaigns, boxes from an admin, and claiming them. */
class RewardBoxApiTest extends ApiTest {

    /** A campaign of one test would give boxes in the next ones. */
    @AfterEach
    void stopCampaigns() {
        db.update("UPDATE reward_campaign SET enabled = FALSE");
    }

    @Test
    void theDailyGiftComesOncePerGameDayAndTheCycleGoesOn() throws Exception {
        long account = newPlayer(1, 0, 0);
        JsonNode first = get(account, "/me/rewards").getBody();
        assertThat(first.get("boxes")).hasSize(1);
        assertThat(first.at("/boxes/0/source").asText()).as("no campaign runs").isEqualTo("DAILY_LOGIN");
        assertThat(first.at("/boxes/0/sourceRef").asText()).isEqualTo(today().toString());
        assertThat(first.at("/boxes/0/reward").toString()).isEqualTo("{\"blue\":100,\"red\":0,\"exp\":0,\"items\":[]}");
        assertThat(first.at("/boxes/0/expiresAt").asText()).isEqualTo(today().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toString());
        assertThat(first.get("calendar").toString()).startsWith("{\"nextDay\":1,\"claimedToday\":false,\"days\":[{\"blue\":100,");
        assertThat(first.at("/calendar/loginDays").asInt()).isEqualTo(1);
        assertThat(get(account, "/me/rewards").getBody().get("boxes")).as("looking again makes nothing new").hasSize(1);

        Answer claim = claim(account, first.at("/boxes/0/id").asLong());
        assertThat(claim.getStatus()).isEqualTo(200);
        assertThat(claim.text("received.blue")).isEqualTo("100");
        assertThat(claim.text("wallet.blue")).isEqualTo("100");
        JsonNode after = get(account, "/me/rewards").getBody();
        assertThat(after.get("boxes")).isEmpty();
        assertThat(after.at("/calendar/nextDay").asInt()).isEqualTo(2);
        assertThat(after.at("/calendar/claimedToday").asBoolean()).isTrue();
        assertThat(count("player_login_calendar WHERE account_id = ? AND login_days = 1", account)).as("one login day").isEqualTo(1);

        clock.goForward(Duration.ofDays(1));
        JsonNode tomorrow = get(account, "/me/rewards").getBody();
        assertThat(box(tomorrow, "DAILY_LOGIN").at("/reward/blue").asInt()).as("day 2").isEqualTo(50);
        assertThat(tomorrow.at("/calendar/loginDays").asInt()).isEqualTo(2);
    }

    @Test
    void aMissedDayDoesntResetTheCycleAndAnOldBoxCantBeClaimed() throws Exception {
        long account = newPlayer(1, 0, 0);
        assertThat(claim(account, openBox(account, "DAILY_LOGIN")).getStatus()).isEqualTo(200);
        clock.goForward(Duration.ofDays(1));
        long notClaimed = openBox(account, "DAILY_LOGIN");
        clock.goForward(Duration.ofDays(2));
        Answer late = claim(account, notClaimed);
        assertThat(late.getStatus()).isEqualTo(409);
        assertThat(late.errorCode()).isEqualTo("REWARD_EXPIRED");
        JsonNode now = get(account, "/me/rewards").getBody();
        assertThat(box(now, "DAILY_LOGIN").at("/reward/blue").asInt()).as("still day 2 of the cycle").isEqualTo(50);
        assertThat(now.at("/calendar/nextDay").asInt()).isEqualTo(2);
    }

    @Test
    void aVipGetsMoreGemsInTheDailyGift() throws Exception {
        long account = newPlayer(1, 0, 0);
        db.update("UPDATE player SET vip_level = 4 WHERE account_id = ?", account);
        JsonNode rewards = get(account, "/me/rewards").getBody();
        assertThat(box(rewards, "DAILY_LOGIN").at("/reward/blue").asInt()).as("+50 %").isEqualTo(150);
        assertThat(rewards.at("/calendar/days/6/blue").asInt()).isEqualTo(300);
    }

    @Test
    void twoClaimsAtTheSameTimeGiveOnce() throws Exception {
        long account = newPlayer(1, 0, 0);
        long box = openBox(account, "DAILY_LOGIN");
        List<Answer> answers = parallel(6, i -> () -> claim(account, box));
        assertThat(answers.stream().filter(a -> a.getStatus() == 200).count()).isEqualTo(1);
        assertThat(answers.stream().filter(a -> "REWARD_CLAIMED".equals(a.errorCode())).count()).isEqualTo(5);
        assertThat(wallet(account)).isEqualTo("[100, 0]");
        assertThat(count("wallet_tx WHERE account_id = ? AND reason = 'REWARD'", account)).isEqualTo(1);
    }

    @Test
    void aRepeatedClaimWithTheSameKeyGetsTheFirstAnswer() throws Exception {
        long account = newPlayer(1, 0, 0);
        long box = openBox(account, "DAILY_LOGIN");
        Answer first = post(account, "/me/rewards/" + box + "/claim", "box-claim-key-1", "{}");
        Answer again = post(account, "/me/rewards/" + box + "/claim", "box-claim-key-1", "{}");
        assertThat(again.getStatus()).as("a lost answer: the same key again").isEqualTo(200);
        assertThat(again.getBody()).isEqualTo(first.getBody());
        assertThat(wallet(account)).isEqualTo("[100, 0]");
    }

    @Test
    void aBoxOfAnotherPlayerIsNotFound() throws Exception {
        long account = newPlayer(1, 0, 0);
        long box = openBox(account, "DAILY_LOGIN");
        assertThat(claim(newPlayer(1, 0, 0), box).errorCode()).isEqualTo("REWARD_NOT_FOUND");
    }

    @Test
    void theBirthdayGiftIsThereForSevenDaysOncePerYear() throws Exception {
        LocalDate today = today();
        long account = newPlayer(1, 0, 0);
        birthday(account, today.minusDays(6), 31);
        JsonNode gift = box(get(account, "/me/rewards").getBody(), "BIRTHDAY");
        assertThat(gift.at("/reward/blue").asInt()).isEqualTo(300);
        assertThat(gift.get("sourceRef").asText()).isEqualTo(Integer.toString(today.minusDays(6).getYear()));
        assertThat(gift.get("expiresAt").asText()).isEqualTo(today.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toString());
        assertThat(claim(account, gift.get("id").asLong()).getStatus()).isEqualTo(200);
        assertThat(box(get(account, "/me/rewards").getBody(), "BIRTHDAY")).as("once").isNull();

        long sevenDaysLate = newPlayer(1, 0, 0);
        birthday(sevenDaysLate, today.minusDays(7), 31);
        assertThat(box(get(sevenDaysLate, "/me/rewards").getBody(), "BIRTHDAY")).isNull();

        long newAccount = newPlayer(1, 0, 0);
        birthday(newAccount, today, 29);
        assertThat(box(get(newAccount, "/me/rewards").getBody(), "BIRTHDAY")).as("an account younger than 30 days").isNull();
    }

    @Test
    void aCampaignGivesOneBoxToEachPlayerOfItsLevelWhileItRuns() throws Exception {
        long campaign = campaign("'kind': 'HOLIDAY', 'name': {'en': 'Happy New Year', 'ko': '새해 복 많이 받으세요'}, 'minLevel': 5,"
                + " 'reward': {'blue': 200, 'items': [{'code': 'MINE', 'qty': 2}]}", Duration.ZERO, Duration.ofDays(3));
        long low = newPlayer(4, 0, 0);
        assertThat(campaignBox(low, campaign)).isNull();

        long account = newPlayer(5, 0, 0);
        JsonNode box = campaignBox(account, campaign);
        assertThat(box.get("sourceRef").asText()).isEqualTo(Long.toString(campaign));
        assertThat(box.get("name").toString()).isEqualTo("{\"en\":\"Happy New Year\",\"ko\":\"새해 복 많이 받으세요\"}");
        Answer claim = claim(account, box.get("id").asLong());
        assertThat(claim.text("received.items.0.quantity")).isEqualTo("2");
        assertThat(claim.text("wallet.blue")).isEqualTo("200");
        assertThat(campaignBox(account, campaign)).isNull();

        clock.goForward(Duration.ofDays(4));
        assertThat(campaignBox(newPlayer(5, 0, 0), campaign)).as("over").isNull();
    }

    @Test
    void aCompensationIsOnlyForAccountsMadeBeforeItsTime() throws Exception {
        long old = newPlayer(1, 0, 0);
        Instant problem = clock.instant().plusMillis(5);
        Thread.sleep(10);
        long young = newPlayer(1, 0, 0);
        long campaign = campaign("'kind': 'COMPENSATION', 'name': {'en': 'Sorry'}, 'reward': {'red': 5}, 'registeredBefore': '" + problem
                + "'", Duration.ZERO, Duration.ofDays(1));
        assertThat(campaignBox(old, campaign).at("/reward/red").asInt()).isEqualTo(5);
        assertThat(campaignBox(young, campaign)).isNull();
    }

    @Test
    void aCampaignSwitchedOffStopsItsUnclaimedBoxes() throws Exception {
        String fields = "'kind': 'HOLIDAY', 'name': {'en': 'Oops'}, 'reward': {'blue': 99999}";
        long campaign = campaign(fields, Duration.ZERO, Duration.ofDays(1));
        long account = newPlayer(1, 0, 0);
        long box = campaignBox(account, campaign).get("id").asLong();
        JsonNode before = get(ADMIN, "/admin/player/campaigns").getBody().get(0);
        assertThat(before.get("id").asLong()).as("newest first").isEqualTo(campaign);
        ObjectNode stopped = before.deepCopy();
        stopped.put("enabled", false).put("reason", "a wrong amount");
        Answer answer = put(ADMIN, "/admin/player/campaigns/" + campaign, stopped.toString().replace('"', '\''));
        assertThat(answer.getStatus()).as("the GET answer goes back as it is: " + answer.getBody()).isEqualTo(200);
        assertThat(campaignBox(account, campaign)).isNull();
        assertThat(claim(account, box).errorCode()).isEqualTo("REWARD_EXPIRED");
        assertThat(wallet(account)).isEqualTo("[0, 0]");
        assertThat(count("admin_audit WHERE action = 'CAMPAIGN_CHANGE' AND target_id = ?", Long.toString(campaign))).isEqualTo(1);
    }

    @Test
    void aLaterEndOfACampaignKeepsItsBoxesOpen() throws Exception {
        String fields = "'kind': 'HOLIDAY', 'name': {'en': 'Longer'}, 'reward': {'blue': 7}";
        long campaign = campaign(fields, Duration.ZERO, Duration.ofHours(1));
        long account = newPlayer(1, 0, 0);
        long box = campaignBox(account, campaign).get("id").asLong();
        JsonNode before = get(ADMIN, "/admin/player/campaigns").getBody().get(0);
        Instant newEnd = Instant.parse(before.get("endsAt").asText()).plus(Duration.ofDays(2));
        assertThat(put(ADMIN, "/admin/player/campaigns/" + campaign, "{" + fields + ", 'startsAt': '" + before.get("startsAt").asText()
                + "', 'endsAt': '" + newEnd + "', 'minLevel': 1, 'enabled': true, 'reason': 'one more weekend'}").getStatus()).isEqualTo(200);
        clock.goForward(Duration.ofDays(1));
        assertThat(campaignBox(account, campaign).get("expiresAt").asText()).isEqualTo(newEnd.toString());
        assertThat(claim(account, box).getStatus()).isEqualTo(200);
    }

    @Test
    void anEarlierEndOfACampaignStopsItsBoxesThen() throws Exception {
        String fields = "'kind': 'HOLIDAY', 'name': {'en': 'Shorter'}, 'reward': {'blue': 7}";
        long campaign = campaign(fields, Duration.ZERO, Duration.ofDays(1));
        long account = newPlayer(1, 0, 0);
        long box = campaignBox(account, campaign).get("id").asLong();
        JsonNode before = get(ADMIN, "/admin/player/campaigns").getBody().get(0);
        assertThat(put(ADMIN, "/admin/player/campaigns/" + campaign, "{" + fields + ", 'startsAt': '" + before.get("startsAt").asText()
                + "', 'endsAt': '" + clock.instant().plus(Duration.ofMinutes(1)) + "', 'minLevel': 1, 'enabled': true, 'reason': 'ends today'}")
                .getStatus()).isEqualTo(200);
        clock.goForward(Duration.ofMinutes(2));
        assertThat(claim(account, box).errorCode()).isEqualTo("REWARD_EXPIRED");
    }

    @Test
    void theAdminApiRefusesWrongCampaigns() throws Exception {
        assertThat(newCampaign("'kind': 'HOLIDAY', 'name': {'en': 'Long'}, 'reward': {'blue': 1}", Duration.ZERO, Duration.ofDays(61))
                .text("error.message")).contains("at most 60 days");
        assertThat(newCampaign("'kind': 'HOLIDAY', 'name': {'en': 'Skin'}, 'reward': {'items': [{'code': '" + skin() + "', 'qty': 1}]}",
                Duration.ZERO, Duration.ofDays(1)).text("error.message")).contains("only equipment and exp boxes");
        assertThat(newCampaign("'kind': 'HOLIDAY', 'name': {'ko': '한국어'}, 'reward': {'blue': 1}", Duration.ZERO, Duration.ofDays(1))
                .text("error.message")).contains("English");
        assertThat(newCampaign("'kind': 'HOLIDAY', 'name': {'en': 'Zero'}, 'reward': {'blue': 0}", Duration.ZERO, Duration.ofDays(1))
                .errorCode()).isEqualTo("CAMPAIGN_INVALID");
        assertThat(newCampaign("'kind': 'HOLIDAY', 'name': {'en': 'Who'}, 'reward': {'blue': 1}, 'registeredBefore': '2026-01-01T00:00:00Z'",
                Duration.ZERO, Duration.ofDays(1)).text("error.message")).contains("only for a compensation");

        long campaign = campaign("'kind': 'HOLIDAY', 'name': {'en': 'Started'}, 'reward': {'blue': 1}", Duration.ofMinutes(-1), Duration.ofDays(1));
        Answer moved = put(ADMIN, "/admin/player/campaigns/" + campaign, "{'kind': 'HOLIDAY', 'name': {'en': 'Started'}, 'reward': {'blue': 1},"
                + " 'startsAt': '" + clock.instant() + "', 'endsAt': '" + clock.instant().plus(Duration.ofDays(1)) + "', 'minLevel': 1,"
                + " 'enabled': true, 'reason': 'test'}");
        assertThat(moved.text("error.message")).contains("its start can't move");
        assertThat(put(ADMIN, "/admin/player/campaigns/" + campaign, "{'kind': 'HOLIDAY', 'name': {'en': 'Started'}, 'reward': {'blue': 1},"
                + " 'startsAt': '" + clock.instant() + "', 'endsAt': '" + clock.instant().plus(Duration.ofDays(1)) + "', 'reason': 'test'}")
                .errorCode()).as("enabled and minLevel are always sent").isEqualTo("VALIDATION_FAILED");
        assertThat(newCampaign("'kind': 'HOLIDAY', 'name': {'en': 'Big'}, 'reward': {'blue': 1000001}", Duration.ZERO, Duration.ofDays(1))
                .text("error.message")).contains("at most 1000000");
        assertThat(newCampaign("'kind': 'HOLIDAY', 'name': {'en': 'Many'}, 'reward': {'items': [{'code': 'MINE', 'qty': 1001}]}",
                Duration.ZERO, Duration.ofDays(1)).text("error.message")).contains("at most 1000 of MINE");
    }

    @Test
    void aCampaignIsMadeOnceWithItsKey() throws Exception {
        Instant start = clock.instant();
        String body = "{'kind': 'HOLIDAY', 'name': {'en': 'Once'}, 'reward': {'blue': 3}, 'startsAt': '" + start + "', 'endsAt': '"
                + start.plus(Duration.ofDays(1)) + "', 'minLevel': 1, 'enabled': true, 'reason': 'only a test'}";
        Answer first = post(ADMIN, "/admin/player/campaigns", "campaign-key-1", body);
        assertThat(first.getStatus()).isEqualTo(200);
        assertThat(post(ADMIN, "/admin/player/campaigns", "campaign-key-1", body).getBody()).isEqualTo(first.getBody());
        assertThat(count("reward_campaign WHERE name->>'$.en' = 'Once'")).isEqualTo(1);
    }

    @Test
    void theBirthdayGiftCanOnlyBeSetToSensibleNumbers() throws Exception {
        assertThat(put(ADMIN, "/admin/player/settings/reward.birthday-blue", "{'value': 2000000000, 'reason': 'only a test'}").errorCode())
                .isEqualTo("SETTING_WRONG_VALUE");
        setting("reward.birthday-blue", 300);
    }

    @Test
    void anAdminBoxWithItems() throws Exception {
        long account = newPlayer(1, 0, 0);
        String expBox = db.queryForObject("SELECT MIN(code) FROM item_def WHERE category = 'EXP_BOX'", String.class);
        Answer box = post(ADMIN, "/admin/player/players/{id}/boxes", "admin-box-items", "{'reward': {'items': [{'code': 'MINE', 'qty': 3},"
                + " {'code': '" + expBox + "', 'qty': 1}]}, 'reason': 'a gift'}", account);
        assertThat(box.getStatus()).as(box.getBody().toString()).isEqualTo(200);
        Answer claim = claim(account, box.at("id").asLong());
        assertThat(claim.text("received.items.0.quantity")).isEqualTo("3");
        assertThat(claim.at("received.exp").asLong()).as("the exp box is opened").isGreaterThan(0);
        assertThat(post(ADMIN, "/admin/player/players/{id}/boxes", "admin-box-big", "{'reward': {'red': 1000001}, 'reason': 'typo'}",
                account).errorCode()).isEqualTo("BOX_INVALID");
    }

    @Test
    void anAdminGivesABoxOnceWithItsKey() throws Exception {
        long account = newPlayer(1, 0, 0);
        db.update("UPDATE player SET status = 'BANNED' WHERE account_id = ?", account);
        String body = "{'reward': {'blue': 500, 'exp': 200}, 'reason': 'sorry for the lost match'}";
        Answer first = post(ADMIN, "/admin/player/players/{id}/boxes", "admin-box-key-1", body, account);
        assertThat(first.getStatus()).isEqualTo(200);
        assertThat(first.text("source")).isEqualTo("ADMIN");
        assertThat(post(ADMIN, "/admin/player/players/{id}/boxes", "admin-box-key-1", body, account).text("id")).isEqualTo(first.text("id"));
        assertThat(count("reward_box WHERE account_id = ?", account)).isEqualTo(1);
        assertThat(first.text("sourceRef")).isEqualTo(
                db.queryForObject("SELECT MAX(id) FROM admin_audit WHERE action = 'BOX_GIVE'", Long.class).toString());
        assertThat(post(ADMIN, "/admin/player/players/{id}/boxes", "admin-box-key-2", "{'reward': {'blue': 1}, 'expiresAt': '2020-01-01T00:00:00Z',"
                + " 'reason': 'test'}", account).errorCode()).isEqualTo("BOX_INVALID");

        db.update("UPDATE player SET status = 'ACTIVE' WHERE account_id = ?", account);
        Answer claim = claim(account, first.at("id").asLong());
        assertThat(claim.text("received.exp")).isEqualTo("200");
        assertThat(claim.text("level.level")).isEqualTo("2");
        get(account, "/me/rewards");
        JsonNode history = get(ADMIN, "/admin/player/players/" + account + "/boxes").getBody().get("items");
        assertThat(history.findValuesAsText("source")).startsWith("DAILY_LOGIN").contains("ADMIN");
        assertThat(history.get(history.size() - 1).get("claimedAt").isNull()).as("claimed").isFalse();
    }

    // ---------------------------------------------------------------- helpers

    private LocalDate today() {
        return clock.instant().atZone(ZoneOffset.UTC).toLocalDate();
    }

    private Answer claim(long account, long box) throws Exception {
        return post(account, "/me/rewards/" + box + "/claim", "{}");
    }

    private long openBox(long account, String source) throws Exception {
        return box(get(account, "/me/rewards").getBody(), source).get("id").asLong();
    }

    private JsonNode campaignBox(long account, long campaign) throws Exception {
        for (JsonNode box : get(account, "/me/rewards").getBody().get("boxes")) {
            if (box.get("source").asText().equals("CAMPAIGN") && box.get("sourceRef").asLong() == campaign) {
                return box;
            }
        }
        return null;
    }

    private static JsonNode box(JsonNode rewards, String source) {
        for (JsonNode box : rewards.get("boxes")) {
            if (box.get("source").asText().equals(source)) {
                return box;
            }
        }
        return null;
    }

    private void birthday(long account, LocalDate birthday, int accountAgeDays) {
        db.update("UPDATE player SET birth_month = ?, birth_day = ?, created_at = ? WHERE account_id = ?", birthday.getMonthValue(),
                birthday.getDayOfMonth(), java.sql.Timestamp.from(clock.instant().minus(Duration.ofDays(accountAgeDays))), account);
    }

    private Answer newCampaign(String fields, Duration startsIn, Duration lasts) throws Exception {
        Instant start = clock.instant().plus(startsIn);
        return post(ADMIN, "/admin/player/campaigns", "{" + fields + (fields.contains("'minLevel'") ? "" : ", 'minLevel': 1")
                + ", 'enabled': true, 'startsAt': '" + start + "', 'endsAt': '" + start.plus(lasts) + "', 'reason': 'only a test'}");
    }

    private long campaign(String fields, Duration startsIn, Duration lasts) throws Exception {
        Answer answer = newCampaign(fields, startsIn, lasts);
        assertThat(answer.getStatus()).as(answer.getBody().toString()).isEqualTo(200);
        return answer.at("id").asLong();
    }

    private String skin() {
        return db.queryForObject("SELECT MIN(code) FROM item_def WHERE category = 'SKIN'", String.class);
    }
}
