package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.NightlyCheck;
import io.tanio.test.Answer;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The treasury of a guild (guild.md §3, D164, D172): income from counted matches (MatchRecorded of ranking), payouts by the leader
 * with an event per payout, the daily limits, the corrections of an admin, the rules of the end of a guild and the nightly check.
 */
class GuildTreasuryApiTest extends ApiTest {

    private static final AtomicInteger NEXT_TAG = new AtomicInteger(500);
    private static final int BLUE = 1;
    private static final int RED = 2;
    /** Members of a guild for long enough: they earn for the treasury and may get payouts. */
    private static final String LONG_AGO = "2026-01-01 00:00:00";

    @Autowired
    List<NightlyCheck> checks;

    @BeforeEach
    void normalLimits() throws Exception {
        setting("guild.treasury-daily-cap", 1000);
        setting("guild.payout-daily-cap", 1000);
    }

    @Test
    void aWonMatchFillsTheTreasuryOnceWithTheLevelBonusUpToTheDailyCap() throws Exception {
        long leader = player(10);
        long guildId = guild(leader);
        long member = joined(guildId);
        long late = joined(guildId);
        long other = player();
        longAgo(leader, member, late);
        String first = match(UUID.randomUUID(), BLUE, won(leader, BLUE, 3, 300), won(member, BLUE, 2, 200),
                part(late, BLUE, true, false, 0, 30), part(other, RED, false, true, 5, 400));

        assertDone(events(first));
        assertThat(treasury(guildId)).as("(20 × 2 + 1 × 5) × 102 % at level 1, floored").isEqualTo(45);
        assertThat(stats(guildId)).as("matches, wins, kills, seconds of the qualified members").isEqualTo("1 1 5 500");
        assertThat(db.queryForObject("SELECT CONCAT(team_income_blue, ' ', paid_matches) FROM guild_daily WHERE guild_id = ?",
                String.class, guildId)).isEqualTo("45 1");
        events(first);
        assertThat(treasury(guildId)).as("the same match again").isEqualTo(45);

        setting("guild.treasury-daily-cap", 100);
        assertDone(events(match(UUID.randomUUID(), BLUE, won(leader, BLUE, 3, 300), won(member, BLUE, 2, 200))));
        assertThat(treasury(guildId)).isEqualTo(90);
        assertDone(events(match(UUID.randomUUID(), BLUE, won(leader, BLUE, 3, 300), won(member, BLUE, 2, 200))));
        assertThat(treasury(guildId)).as("the daily cap").isEqualTo(100);
        assertDone(events(match(UUID.randomUUID(), BLUE, won(leader, BLUE, 3, 300), won(member, BLUE, 2, 200))));
        assertThat(treasury(guildId)).isEqualTo(100);
        assertThat(stats(guildId)).isEqualTo("4 4 20 2000");

        Answer seen = get(late, "/social/guild/treasury");
        assertThat(seen.getStatus()).as(seen.getBody().toString()).isEqualTo(200);
        assertThat(seen.at("blue").asLong()).isEqualTo(100);
        assertThat(seen.at("todayIncome").asLong()).isEqualTo(100);
        assertThat(seen.at("dailyCap").asLong()).isEqualTo(100);
        assertThat(seen.at("history.items")).hasSize(3);
        assertThat(seen.text("history.items.0.reason")).isEqualTo("MATCH");
        assertThat(seen.at("history.items.0.delta").asLong()).isEqualTo(10);
        assertThat(seen.at("history.items.0.balanceAfter").asLong()).isEqualTo(100);
        assertThat(get(other, "/social/guild/treasury").errorCode()).isEqualTo("GUILD_NONE");
        assertThat(guildProblems(guildId)).isEmpty();
    }

    @Test
    void noIncomeForAGuildOnBothSidesForOneWinnerOrForNewMembers() throws Exception {
        long leader = player(10);
        long guildId = guild(leader);
        long member = joined(guildId);
        long third = joined(guildId);
        longAgo(leader, member);

        assertDone(events(match(UUID.randomUUID(), BLUE, won(leader, BLUE, 3, 300), won(member, BLUE, 2, 200),
                part(third, RED, false, false, 0, 10))));
        assertThat(treasury(guildId)).as("a member on the losing team, even one not qualified").isZero();
        assertThat(stats(guildId)).as("a match, no win").isEqualTo("1 0 5 500");

        assertDone(events(match(UUID.randomUUID(), BLUE, won(leader, BLUE, 3, 300), part(member, BLUE, true, false, 1, 20))));
        assertThat(treasury(guildId)).as("one qualified winner").isZero();

        assertDone(events(match(UUID.randomUUID(), BLUE, won(leader, BLUE, 3, 300), won(third, BLUE, 1, 100))));
        assertThat(treasury(guildId)).as("the second joined less than 24 h before the end").isZero();

        assertDone(events(match(UUID.randomUUID(), 0, part(leader, BLUE, null, true, 3, 300), part(member, BLUE, null, true, 2, 200))));
        assertThat(treasury(guildId)).as("a draw").isZero();
        assertThat(stats(guildId)).as("wins: the 2nd and 3rd match").isEqualTo("4 2 17 1700");

        String guildMatch = match(UUID.randomUUID(), BLUE, won(leader, BLUE, 3, 300), won(member, BLUE, 2, 200))
                .replace("'participants'", "'guildMatchId': 7, 'participants'");
        assertDone(events(guildMatch));
        assertThat(treasury(guildId)).as("a guild match pays by its own rules (D174)").isZero();
        assertThat(stats(guildId)).isEqualTo("4 2 17 1700");
    }

    @Test
    void theLeaderPaysMembersOnceWithAnEventForEachAndWithinTheLimits() throws Exception {
        long leader = player(10);
        long guildId = guild(leader);
        long a = joined(guildId);
        long b = joined(guildId);
        long fresh = joined(guildId);
        longAgo(leader, a, b);
        assertThat(correct(guildId, "k-" + UUID.randomUUID(), 500).at("blue").asLong()).isEqualTo(500);
        String key = "pay-" + UUID.randomUUID();
        String body = "{'allocations': [{'accountId': " + b + ", 'amount': 50}, {'accountId': " + a + ", 'amount': 100}], 'phraseId': 1}";

        Answer paid = postOnce(leader, key, "/social/guild/treasury/distribute", body);
        assertThat(paid.getStatus()).as(paid.getBody().toString()).isEqualTo(200);
        assertThat(paid.at("blue").asLong()).isEqualTo(350);
        assertThat(paid.at("payouts")).hasSize(2);
        assertThat(paid.at("payouts.0.accountId").asLong()).as("in account order").isEqualTo(a);
        assertThat(postOnce(leader, key, "/social/guild/treasury/distribute", body).getBody()).as("a repeat").isEqualTo(paid.getBody());
        assertThat(treasury(guildId)).isEqualTo(350);
        List<String> sent = db.queryForList("SELECT CONCAT(aggregate_id, ' ', JSON_EXTRACT(payload, '$.blue'), ' ',"
                + " JSON_EXTRACT(payload, '$.guildId'), ' ', JSON_EXTRACT(payload, '$.phraseId')) FROM outbox"
                + " WHERE type = 'GuildPayoutIssued' AND destination = 'player' AND JSON_EXTRACT(payload, '$.guildId') = ? ORDER BY id",
                String.class, guildId);
        assertThat(sent).containsExactly(a + " 100 " + guildId + " 1", b + " 50 " + guildId + " 1");

        assertThat(distribute(a, a, 10).errorCode()).as("only the leader").isEqualTo("GUILD_NOT_ALLOWED");
        assertThat(distribute(leader, a, 351).errorCode()).isEqualTo("GUILD_TREASURY_TOO_LOW");
        assertThat(distribute(leader, player(), 10).errorCode()).isEqualTo("GUILD_MEMBER_NOT_FOUND");
        assertThat(distribute(leader, fresh, 10).errorCode()).isEqualTo("GUILD_PAYOUT_TOO_EARLY");
        assertThat(postOnce(leader, "x-" + UUID.randomUUID(), "/social/guild/treasury/distribute",
                "{'allocations': [{'accountId': " + a + ", 'amount': 1}, {'accountId': " + a + ", 'amount': 2}]}").errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(postOnce(leader, "x-" + UUID.randomUUID(), "/social/guild/treasury/distribute", "{'allocations': []}").errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(distribute(leader, a, 0).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(postOnce(leader, "x-" + UUID.randomUUID(), "/social/guild/treasury/distribute", "{'allocations': [null]}").errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(post(leader, "/social/guild/treasury/distribute", "{'allocations': [{'accountId': " + a + ", 'amount': 1}]}")
                .errorCode()).as("without an Idempotency-Key").isEqualTo("VALIDATION_FAILED");
        assertThat(postOnce(leader, key, "/social/guild/treasury/distribute", "{'allocations': [{'accountId': " + a + ", 'amount': 1}]}")
                .errorCode()).as("the key of another request").isEqualTo("IDEMPOTENCY_KEY_REUSED");

        setting("guild.payout-daily-cap", 120);
        Answer capped = postOnce(leader, "x-" + UUID.randomUUID(), "/social/guild/treasury/distribute",
                "{'allocations': [{'accountId': " + b + ", 'amount': 10}, {'accountId': " + a + ", 'amount': 30}]}");
        assertThat(capped.errorCode()).isEqualTo("GUILD_PAYOUT_DAILY_CAP");
        assertThat(capped.text("error.message")).contains("Player " + a + " can get 20 more");
        assertThat(treasury(guildId)).as("all or nothing").isEqualTo(350);
        assertThat(db.queryForObject("SELECT blue FROM guild_payout_daily WHERE account_id = ?", Long.class, b)).isEqualTo(50);
        assertThat(distribute(leader, a, 20).getStatus()).isEqualTo(200);

        Answer seen = get(b, "/social/guild/treasury?limit=2");
        assertThat(seen.at("history.items")).hasSize(2);
        assertThat(seen.text("history.items.0.reason")).isEqualTo("PAYOUT");
        assertThat(seen.at("history.items.0.accountId").asLong()).isEqualTo(a);
        assertThat(seen.at("history.items.0.delta").asLong()).isEqualTo(-20);
        assertThat(absent(seen.at("history.items.0.phraseId"))).isTrue();
        assertThat(seen.at("history.items.1.accountId").asLong()).isEqualTo(b);
        Answer older = get(b, "/social/guild/treasury?limit=10&cursor=" + seen.text("history.nextCursor"));
        assertThat(older.at("history.items")).extracting(n -> n.get("reason").asText()).containsExactly("PAYOUT", "ADMIN");
        assertThat(older.at("history.items.0.phraseId").asInt()).isEqualTo(1);
        assertThat(absent(older.at("history.items.1.refId"))).as("a member doesn't see the audit id of a correction").isTrue();
        assertThat(get(ADMIN, "/admin/lobby/guilds/{id}/treasury", guildId).at("history.items.3.refId").asLong()).isPositive();
        assertThat(absent(older.at("history.nextCursor"))).as("the last page").isTrue();
        assertThat(guildProblems(guildId)).isEmpty();
    }

    @Test
    void theDailyLimitCountsThePayoutsOfAllGuildsAndABannedMemberGetsNothing() throws Exception {
        long leader = player(10);
        long guildId = guild(leader);
        long member = joined(guildId);
        long banned = joined(guildId);
        longAgo(leader, member, banned);
        correct(guildId, "k-" + UUID.randomUUID(), 500);
        assertThat(distribute(leader, member, 10).getStatus()).isEqualTo(200);
        db.update("UPDATE guild_payout_daily SET blue = 990 WHERE account_id = ?", member); // as if another guild had paid today

        Answer capped = distribute(leader, member, 11);
        assertThat(capped.errorCode()).isEqualTo("GUILD_PAYOUT_DAILY_CAP");
        assertThat(capped.text("error.message")).contains("can get 10 more");
        assertThat(distribute(leader, member, 10).getStatus()).isEqualTo(200);

        assertDone(events(card(banned, "P" + banned, 42, "BANNED", 2)));
        assertThat(distribute(leader, banned, 10).errorCode()).isEqualTo("PLAYER_NOT_FOUND");
        assertThat(treasury(guildId)).isEqualTo(480);
    }

    @Test
    void theLastMemberPaysItselfOutAndADeletedAccountWritesTheRestOff() throws Exception {
        long leader = player(10);
        long guildId = guild(leader);
        longAgo(leader);
        correct(guildId, "k-" + UUID.randomUUID(), 50);
        assertThat(distribute(leader, leader, 50).getStatus()).isEqualTo(200);
        assertThat(delete(leader, "/social/guild").getStatus()).as("now the treasury is empty").isEqualTo(204);

        long alone = player(10);
        long other = guild(alone);
        correct(other, "k-" + UUID.randomUUID(), 40);
        assertDone(events(status(alone, "DELETED")));
        assertThat(db.queryForObject("SELECT status FROM guild WHERE id = ?", String.class, other)).isEqualTo("DISBANDED");
        assertThat(treasury(other)).isZero();
        assertThat(get(ADMIN, "/admin/lobby/guilds/{id}/treasury", other).text("history.items.0.reason")).isEqualTo("DISBAND");
        assertThat(guildProblems(other)).isEmpty();
    }

    @Test
    void theLeaderEmptiesTheTreasuryBeforeTheEndAndAnAdminDisbandWritesItOff() throws Exception {
        long leader = player(10);
        long guildId = guild(leader);
        correct(guildId, "k-" + UUID.randomUUID(), 50);
        assertThat(correct(guildId, "k-" + UUID.randomUUID(), -60).errorCode()).isEqualTo("GUILD_TREASURY_TOO_LOW");
        assertThat(correct(guildId, "k-" + UUID.randomUUID(), 0).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(delete(leader, "/social/guild").errorCode()).isEqualTo("GUILD_TREASURY_NOT_EMPTY");
        assertThat(post(leader, "/social/guild/leave", null).errorCode()).isEqualTo("GUILD_TREASURY_NOT_EMPTY");
        assertThat(treasury(guildId)).isEqualTo(50);

        Answer disbanded = post(ADMIN, "/admin/lobby/guilds/{id}/disband", "{'reason': 'only a test'}", guildId);
        assertThat(disbanded.getStatus()).as(disbanded.getBody().toString()).isEqualTo(200);
        assertThat(treasury(guildId)).isZero();
        Answer ledger = get(ADMIN, "/admin/lobby/guilds/{id}/treasury", guildId);
        assertThat(ledger.getStatus()).isEqualTo(200);
        assertThat(ledger.text("history.items.0.reason")).isEqualTo("DISBAND");
        assertThat(ledger.at("history.items.0.delta").asLong()).isEqualTo(-50);
        assertThat(ledger.text("history.items.1.reason")).isEqualTo("ADMIN");
        assertThat(correct(guildId, "k-" + UUID.randomUUID(), 5).errorCode()).as("a disbanded guild").isEqualTo("GUILD_NOT_FOUND");
        assertThat(guildProblems(guildId)).isEmpty();

        long other = guild(player(10));
        String key = "k-" + UUID.randomUUID();
        Answer once = correct(other, key, 70);
        assertThat(correct(other, key, 70).getBody()).as("a repeat of the same correction").isEqualTo(once.getBody());
        assertThat(treasury(other)).isEqualTo(70);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM admin_audit WHERE action = 'GUILD_TREASURY' AND target_id = ?", Long.class,
                String.valueOf(other))).isEqualTo(1);
    }

    @Test
    void theNightlyCheckFindsATreasuryThatIsNotItsNewestLedgerRow() throws Exception {
        long guildId = guild(player(10));
        correct(guildId, "k-" + UUID.randomUUID(), 30);
        db.update("UPDATE guild SET treasury_blue = 37 WHERE id = ?", guildId);
        assertThat(guildProblems(guildId)).singleElement().asString().contains("treasury_blue 37, but its newest guild_treasury_tx row")
                .contains("says 30").endsWith("/admin/lobby/guilds/" + guildId + "/treasury");
        db.update("UPDATE guild SET treasury_blue = 30 WHERE id = ?", guildId);
        assertThat(guildProblems(guildId)).isEmpty();

        long other = guild(player(10));
        db.update("UPDATE guild SET treasury_blue = 5 WHERE id = ?", other);
        assertThat(guildProblems(other)).singleElement().asString().contains("treasury_blue 5, but it has no guild_treasury_tx row");
        db.update("UPDATE guild SET treasury_blue = 0 WHERE id = ?", other);
    }

    // ---------------------------------------------------------------- helpers

    /** null, or left out of the JSON. */
    private static boolean absent(JsonNode node) {
        return node.isNull() || node.isMissingNode();
    }

    private Answer distribute(long by, long to, long amount) throws Exception {
        return postOnce(by, "x-" + UUID.randomUUID(), "/social/guild/treasury/distribute",
                "{'allocations': [{'accountId': " + to + ", 'amount': " + amount + "}]}");
    }

    private Answer correct(long guildId, String key, long amount) throws Exception {
        return postOnce(ADMIN, key, "/admin/lobby/guilds/{id}/treasury", "{'amount': " + amount + ", 'reason': 'only a test'}", guildId);
    }

    private long treasury(long guildId) {
        return db.queryForObject("SELECT treasury_blue FROM guild WHERE id = ?", Long.class, guildId);
    }

    /** "matches wins kills seconds", or null without a row. */
    private String stats(long guildId) {
        return db.queryForList("SELECT CONCAT(matches, ' ', wins, ' ', kills, ' ', play_seconds) FROM guild_stats WHERE guild_id = ?",
                String.class, guildId).stream().findFirst().orElse(null);
    }

    private void longAgo(long... accounts) {
        for (long account : accounts) {
            db.update("UPDATE guild_member SET joined_at = ? WHERE account_id = ?", LONG_AGO, account);
        }
    }

    private List<String> guildProblems(long guildId) {
        NightlyCheck check = checks.stream().filter(c -> c.name().equals("guilds")).findFirst().orElseThrow(IllegalStateException::new);
        return check.problems().stream().filter(p -> p.startsWith("guild " + guildId + ":")).collect(Collectors.toList());
    }

    private long player(int level) throws Exception {
        long account = player();
        db.update("UPDATE player_card SET level = ? WHERE account_id = ?", level, account);
        return account;
    }

    private long guild(long leader) throws Exception {
        String tag = "R" + NEXT_TAG.incrementAndGet();
        Answer created = post(leader, "/social/guilds", "{'name': 'Guild " + tag + "', 'tag': '" + tag + "', 'joinPolicy': 'OPEN'}");
        assertThat(created.getStatus()).as(created.getBody().toString()).isEqualTo(200);
        return created.at("guild.guildId").asLong();
    }

    private long joined(long guildId) throws Exception {
        long account = player(1);
        Answer answer = post(account, "/social/guilds/{id}/join-requests", null, guildId);
        assertThat(answer.at("joined").asBoolean()).as(answer.getBody().toString()).isTrue();
        return account;
    }

    private static String won(long account, int team, int kills, int seconds) {
        return part(account, team, true, true, kills, seconds);
    }

    private static String part(long account, int team, Boolean won, boolean qualified, int kills, int seconds) {
        return "{'accountId': " + account + ", 'team': " + team + ", 'guildId': null, 'won': " + won + ", 'qualified': " + qualified
                + ", 'kills': " + kills + ", 'seconds': " + seconds + "}";
    }

    /** MatchRecorded of ranking, ended now. */
    private String match(UUID matchId, int winner, String... participants) {
        String now = clock.instant().toString();
        return "{'eventId': '" + matchId + "', 'type': 'MatchRecorded', 'aggregateId': 1, 'occurredAt': '" + now + "', 'payload':"
                + " {'matchId': '" + matchId + "', 'mode': 'DOMINATION', 'endedAt': '" + now + "', 'endReason': 'GOAL', 'winner': "
                + winner + ", 'participants': [" + String.join(",", participants) + "]}}";
    }
}
