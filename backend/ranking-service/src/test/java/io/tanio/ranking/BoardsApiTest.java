package io.tanio.ranking;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.ranking.boards.application.BoardPurge;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.IsoFields;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The boards (ranking.md §5) and the copy of the public card (§6). */
class BoardsApiTest extends ApiTest {

    @Autowired
    BoardPurge purge;

    @Test
    void theBestScoreOfAPeriodAndTheSumOfKills() throws Exception {
        long a = newAccount();
        long b = newAccount();
        cardOf(a, b);
        played(life(a, minutesAgo(1)).score(500L).kills(2).build(), life(a, minutesAgo(1)).score(300L).kills(3).build(),
                life(b, minutesAgo(1)).score(400L).kills(0).build());

        Answer score = get(a, "/leaderboards/score?mode=FFA&period=day");
        assertThat(score.getStatus()).isEqualTo(200);
        assertThat(score.text("periodKey")).isEqualTo(gameDay(clock.instant()).toString());
        assertThat(score.at("entries")).hasSize(2);
        assertThat(score.at("entries.0.accountId").asLong()).isEqualTo(a);
        assertThat(score.at("entries.0.value").asLong()).isEqualTo(500);
        assertThat(score.text("entries.0.nickname")).isEqualTo("Hero" + a);
        assertThat(score.at("entries.1.rank").asInt()).isEqualTo(2);
        assertThat(score.at("me.rank").asInt()).isEqualTo(1);

        Answer kills = get(b, "/leaderboards/kills?mode=FFA&period=week");
        assertThat(kills.text("periodKey")).isEqualTo(weekKey(gameDay(clock.instant())));
        assertThat(kills.at("entries")).as("no kills, no entry").hasSize(1);
        assertThat(kills.at("entries.0.value").asLong()).isEqualTo(5);
        assertThat(kills.at("me").isNull()).isTrue();

        for (String period : new String[] {"day", "week", "season", "all"}) {
            assertThat(get(a, "/leaderboards/score?mode=FFA&period=" + period).at("me.value").asLong()).as(period).isEqualTo(500);
        }
        assertThat(get(a, "/leaderboards/score?mode=TEAMS2&period=all").at("entries")).as("another mode").isEmpty();
    }

    @Test
    void ofEqualValuesTheOneReachedFirstIsHigher() throws Exception {
        long a = newAccount();
        long b = newAccount();
        long c = newAccount();
        cardOf(a, b, c);
        Instant early = minutesAgo(30);
        played(life(b, early).score(700L).build(), life(c, early).score(700L).build(), life(a, minutesAgo(20)).score(700L).build());
        assertThat(order("/leaderboards/score?mode=FFA&period=all")).as("the same time: the lower account id").containsExactly(b, c, a);

        played(life(a, minutesAgo(40)).score(700L).build(), life(b, minutesAgo(10)).score(600L).build());
        clock.goForward(Duration.ofSeconds(31));
        assertThat(order("/leaderboards/score?mode=FFA&period=all")).as("a late life with the same score and an earlier end")
                .containsExactly(a, b, c);
        assertThat(get(c, "/leaderboards/score?mode=FFA&period=all").at("me.rank").asInt()).isEqualTo(3);
    }

    @Test
    void theTopIsCachedFor30Seconds() throws Exception {
        long a = newAccount();
        cardOf(a);
        played(life(a, minutesAgo(1)).score(100L).build());
        assertThat(get(a, "/leaderboards/score?mode=FFA&period=all").at("entries.0.value").asLong()).isEqualTo(100);
        played(life(a, minutesAgo(1)).score(200L).build());
        Answer cached = get(a, "/leaderboards/score?mode=FFA&period=all");
        assertThat(cached.at("entries.0.value").asLong()).isEqualTo(100);
        assertThat(cached.at("me.value").asLong()).as("the own entry is always new").isEqualTo(200);
        clock.goForward(Duration.ofSeconds(31));
        assertThat(get(a, "/leaderboards/score?mode=FFA&period=all").at("entries.0.value").asLong()).isEqualTo(200);
    }

    @Test
    void bannedPlayersAndPlayersWithoutACardAreNotShown() throws Exception {
        long a = newAccount();
        long b = newAccount();
        long c = newAccount();
        cardOf(a, b);
        played(life(a, minutesAgo(1)).score(100L).build(), life(b, minutesAgo(1)).score(200L).build(),
                life(c, minutesAgo(1)).score(300L).build());
        assertThat(order("/leaderboards/score?mode=FFA&period=all")).containsExactly(b, a);
        assertThat(get(c, "/leaderboards/score?mode=FFA&period=all").at("me").isNull()).as("its card hasn't arrived").isTrue();

        events(card(b, "Hero" + b, 10, "BANNED", 2, clock.instant()));
        clock.goForward(Duration.ofSeconds(31));
        assertThat(order("/leaderboards/score?mode=FFA&period=all")).containsExactly(a);
        assertThat(get(b, "/leaderboards/score?mode=FFA&period=all").at("me").isNull()).isTrue();
        assertThat(get(a, "/leaderboards/score?mode=FFA&period=all").at("me.rank").asInt())
                .as("the banned one isn't counted; the one without a card is, until its card arrives").isEqualTo(2);
        cardOf(c);
        clock.goForward(Duration.ofSeconds(31));
        assertThat(order("/leaderboards/score?mode=FFA&period=all")).containsExactly(c, a);

        events(card(b, "Hero" + b, 10, "ACTIVE", 3, clock.instant()));
        clock.goForward(Duration.ofSeconds(31));
        assertThat(order("/leaderboards/score?mode=FFA&period=all")).as("the entries stayed").containsExactly(c, b, a);
        assertThat(get(a, "/leaderboards/score?mode=FFA&period=all").at("me.rank").asInt()).isEqualTo(3);
    }

    @Test
    void theTagOfTheGuildIsShownOnTheBoards() throws Exception {
        long a = newAccount();
        long b = newAccount();
        cardOf(b);
        assertThat(events(cardInGuild(a, 77, 1), guild(77, "WOLF", 1)).at("done").size()).isEqualTo(2);
        played(life(a, minutesAgo(1)).score(200L).build(), life(b, minutesAgo(1)).score(100L).build());
        Answer board = get(a, "/leaderboards/score?mode=FFA&period=all");
        assertThat(board.text("entries.0.guildTag")).isEqualTo("WOLF");
        assertThat(board.text("entries.1.guildTag")).as("in no guild").isEmpty();
        assertThat(get(a, "/leaderboards/level").text("entries.0.guildTag")).isEqualTo("WOLF");

        events(guild(77, "PACK", 2));
        events(guild(77, "OLD", 0));
        clock.goForward(Duration.ofSeconds(31));
        assertThat(get(a, "/leaderboards/score?mode=FFA&period=all").text("entries.0.guildTag")).as("an older version is ignored")
                .isEqualTo("PACK");
        events(guild(77, null, 3));
        clock.goForward(Duration.ofSeconds(31));
        assertThat(get(a, "/leaderboards/score?mode=FFA&period=all").text("entries.0.guildTag")).as("disbanded").isEmpty();
        assertThat(db.queryForObject("SELECT guild_id FROM player_card WHERE account_id = ?", Long.class, a)).isEqualTo(77L);
        events(card(a, "Hero" + a, 10, "ACTIVE", 2, clock.instant()));
        assertThat(db.queryForObject("SELECT guild_id FROM player_card WHERE account_id = ?", Long.class, a))
                .as("a ProfileChanged without the guild (player-service before step 4f): none").isNull();
    }

    @Test
    void aDeletedPlayerLeavesTheBoardsForGood() throws Exception {
        long a = newAccount();
        long d = newAccount();
        cardOf(a, d);
        played(life(a, minutesAgo(2)).score(100L).build(), life(d, minutesAgo(2)).score(500L).kills(3).build());
        events(card(d, "~" + d, 10, "DELETED", 2, clock.instant()));
        assertThat(count("leaderboard_entry WHERE subject_id = ?", d)).isZero();

        played(life(d, minutesAgo(1)).score(900L).build()); // a result that waited in a spool
        assertThat(count("leaderboard_entry WHERE subject_id = ?", d)).as("nothing new").isZero();
        assertThat(count("life_result WHERE account_id = ?", d)).as("the life itself is kept").isEqualTo(2);
        assertThat(count("leaderboard_entry WHERE subject_id = ?", a)).as("score and kills of 4 periods").isEqualTo(8);
        assertThat(get(a, "/leaderboards/score?mode=FFA&period=all").at("me.rank").asInt()).isEqualTo(1);
        assertThat(order("/leaderboards/level")).doesNotContain(d);
    }

    @Test
    void ranksAreCountedUpTo10000WithoutTheBannedPlayers() throws Exception {
        long me = newAccount();
        cardOf(me);
        played(life(me, minutesAgo(1)).score(500L).build());
        entriesAbove(0, 10_002);
        db.update("INSERT INTO player_card (account_id, nickname, tag, avatar, level, vip_level, hidden, deleted, profile_version)"
                + " SELECT subject_id, 'Cheater', 1, '', 1, 0, TRUE, FALSE, 1 FROM leaderboard_entry WHERE subject_id BETWEEN 500000 AND 500004"
                + " AND period_key = 'all'");
        assertThat(get(me, "/leaderboards/score?mode=FFA&period=all").at("me.rank").asInt()).as("10,002 - 5 banned before").isEqualTo(9998);
        Answer level = get(me, "/leaderboards/level");
        assertThat(level.at("me.rank").asInt()).as("the banned cards aren't counted").isEqualTo(1);

        entriesAbove(10_002, 10_004);
        assertThat(get(me, "/leaderboards/score?mode=FFA&period=all").at("me.rank").asInt()).isEqualTo(10_000);
        entriesAbove(10_004, 10_005);
        assertThat(get(me, "/leaderboards/score?mode=FFA&period=all").at("me.rank").isNull()).as("10,000+").isTrue();
    }

    /** Entries of the accounts 500000 + n, without cards, with scores above 500. */
    private void entriesAbove(int from, int to) {
        String digit = "(SELECT 0 d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5"
                + " UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9)";
        db.update("INSERT INTO leaderboard_entry (board, mode, period_key, subject_id, value, reached_at)"
                + " SELECT 'score', 'FFA', 'all', 500000 + n, 1000 + n, NOW(3) FROM (SELECT a.d + 10 * b.d + 100 * c.d + 1000 * e.d"
                + " + 10000 * f.d AS n FROM " + digit + " a, " + digit + " b, " + digit + " c, " + digit + " e, " + digit + " f) x"
                + " WHERE n >= ? AND n < ?", from, to);
    }

    @Test
    void theLevelBoardOrdersByLevelThenByWhoReachedItFirst() throws Exception {
        long a = newAccount();
        long b = newAccount();
        long c = newAccount();
        events(card(a, "A", 20, "ACTIVE", 1, minutesAgo(10)), card(b, "B", 20, "ACTIVE", 1, minutesAgo(20)),
                card(c, "C", 25, "ACTIVE", 1, minutesAgo(5)));
        assertThat(order("/leaderboards/level")).containsExactly(c, b, a);

        events(card(a, "A2", 20, "ACTIVE", 2, minutesAgo(1)), card(b, "B", 30, "ACTIVE", 1, minutesAgo(1)));
        assertThat(get(a, "/leaderboards/level").text("entries.2.nickname")).as("the top is cached 30 s").isEqualTo("A");
        clock.goForward(Duration.ofSeconds(31));
        assertThat(order("/leaderboards/level")).as("a new name keeps the time; an old version is ignored").containsExactly(c, b, a);
        assertThat(get(a, "/leaderboards/level").text("entries.2.nickname")).isEqualTo("A2");

        events(card(a, "A2", 26, "ACTIVE", 3, minutesAgo(1)));
        clock.goForward(Duration.ofSeconds(31));
        Answer board = get(b, "/leaderboards/level");
        assertThat(order("/leaderboards/level")).containsExactly(a, c, b);
        assertThat(board.text("period")).isEqualTo("all");
        assertThat(board.at("me.rank").asInt()).isEqualTo(3);
        assertThat(board.at("me.value").asInt()).isEqualTo(20);
    }

    @Test
    void wrongRequests() throws Exception {
        assertThat(get(1, "/leaderboards/guild?mode=FFA").errorCode()).isEqualTo("BOARD_NOT_FOUND");
        assertThat(get(1, "/leaderboards/score").errorCode()).as("no mode").isEqualTo("VALIDATION_FAILED");
        assertThat(get(1, "/leaderboards/score?mode=SOCCER").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(get(1, "/leaderboards/score?mode=FFA&period=month").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(get(1, "/leaderboards/score?mode=FFA&limit=500").getStatus()).as("at most 100 rows").isEqualTo(200);
    }

    @Test
    void theSeasonBoardStartsOnTheFirstDayOfTheSetting() throws Exception {
        long a = newAccount();
        cardOf(a);
        season("\"2099-01-05\"");
        played(life(a, minutesAgo(1)).score(100L).build());
        Answer before = get(a, "/leaderboards/score?mode=FFA&period=season");
        assertThat(before.at("periodKey").isNull()).isTrue();
        assertThat(before.at("entries")).isEmpty();
        assertThat(count("leaderboard_entry WHERE subject_id = ? AND period_key LIKE 'S%'", a)).isZero();

        season("\"" + gameDay(clock.instant()).minusDays(30) + "\"");
        played(life(a, minutesAgo(1)).score(50L).build());
        Answer second = get(a, "/leaderboards/score?mode=FFA&period=season");
        assertThat(second.text("periodKey")).as("days 28 to 55").isEqualTo("S2");
        assertThat(second.at("me.value").asLong()).isEqualTo(50);

        season("\"soon\"");
        played(life(a, minutesAgo(1)).score(70L).build()); // a broken setting stops only the season board
        assertThat(get(a, "/leaderboards/score?mode=FFA&period=season").at("periodKey").isNull()).isTrue();
    }

    @Test
    void aLateLifeCountsInThePeriodsOfItsEnd() throws Exception {
        long a = newAccount();
        Instant ended = clock.instant().minus(Duration.ofDays(8));
        played(life(a, ended).score(100L).kills(1).build());
        LocalDate day = gameDay(ended);
        assertThat(count("leaderboard_entry WHERE subject_id = ? AND period_key = ?", a, day.toString())).isEqualTo(2);
        assertThat(count("leaderboard_entry WHERE subject_id = ? AND period_key = ?", a, weekKey(day))).isEqualTo(2);
        assertThat(count("leaderboard_entry WHERE subject_id = ? AND period_key = ?", a, weekKey(gameDay(clock.instant())))).isZero();
        assertThat(count("leaderboard_entry WHERE subject_id = ? AND period_key = 'all'", a)).isEqualTo(2);
    }

    @Test
    void theNightlyPurgeDeletesOnlyOldDaysAndWeeks() throws Exception {
        LocalDate today = gameDay(clock.instant());
        String[] keys = {today.minusDays(36).toString(), today.minusDays(35).toString(), weekKey(today.minusWeeks(14)),
                weekKey(today.minusWeeks(13)), "S1", "all"};
        for (String key : keys) {
            for (long account = 1; account <= 3; account++) {
                db.update("INSERT INTO leaderboard_entry (board, mode, period_key, subject_id, value, reached_at)"
                        + " VALUES ('score', 'FFA', ?, ?, 10, NOW(3))", key, account);
            }
        }

        assertThat(purge.purge()).isEqualTo("2 periods, 6 rows");

        assertThat(count("leaderboard_entry WHERE period_key IN (?, ?)", keys[0], keys[2])).isZero();
        assertThat(count("leaderboard_entry")).isEqualTo(12);
    }

    private java.util.List<Long> order(String path) throws Exception {
        java.util.List<Long> accounts = new java.util.ArrayList<>();
        get(1, path).at("entries").forEach(e -> accounts.add(e.get("accountId").asLong()));
        return accounts;
    }

    private void season(String value) {
        db.update("UPDATE setting SET value = ? WHERE name = 'season.first-day'", value);
        settings.readAgain();
    }

    private static LocalDate gameDay(Instant at) {
        return at.atZone(ZoneOffset.UTC).toLocalDate(); // tanio.game-day.zone of the tests
    }

    private static String weekKey(LocalDate day) {
        return String.format("%d-W%02d", day.get(IsoFields.WEEK_BASED_YEAR), day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
    }
}
