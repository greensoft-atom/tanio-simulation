package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.GameDay;
import io.tanio.common.data.Seasons;
import io.tanio.lobby.contest.application.ContestEngine;
import io.tanio.lobby.guild.application.GuildNews;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/**
 * Guild contests (guild-battles.md §5, §5.1, D184): the season contest made while contests are on, its close when no guild match of
 * the season is open (at the latest 30 min after its end), the places by the season rating, the prizes into the treasuries with a box
 * for the players who played, the news post, and the admin's list, change, cancel and standings. The test calls the steps of the
 * engine itself; its job doesn't run here (tanio.lobby.contests-every). The season contests of the tests have their own keys (S9x)
 * and season rows, apart from the guilds of the other tests.
 */
@RecordApplicationEvents
class ContestTest extends ApiTest {

    private static final AtomicInteger NEXT_TAG = new AtomicInteger(100);
    private static final String PRIZES = "{'places': [1000, 500], 'tiers': {'DIAMOND': 300, 'GOLD': 100}, 'box': {'blue': 50},"
            + " 'boxDays': 7}";

    @Autowired
    ContestEngine engine;
    @Autowired
    GameDay gameDay;
    @Autowired
    Seasons seasons;
    @Autowired
    ApplicationEvents events;

    @AfterEach
    void contestsOff() throws Exception {
        setting("contest.enabled", 0);
        setting("contest.close-after-minutes", 30);
        setting("contest.season-min-wars", 10);
    }

    @Test
    void theSeasonContestOfTheRunningSeasonIsMadeOnceAndOnlyWhileContestsAreOn() throws Exception {
        int season = seasons.number(gameDay.of(clock.instant())); // other tests move the clock on
        String key = Seasons.key(season);
        assertThat(season).as("the seed's first day, 2026-12-21, is before today").isPositive();
        assertThat(engine.makeSeason(clock.instant())).as("off at the start").isEmpty();
        assertThat(seasonContests(key)).isZero();
        assertThat(put(ADMIN, "/admin/lobby/settings/contest.enabled", "{'value': 2, 'reason': 'only a test'}").errorCode())
                .isEqualTo("SETTING_WRONG_VALUE");

        setting("contest.enabled", 1);
        assertThat(engine.run()).isEqualTo("made " + key);
        assertThat(engine.run()).isEqualTo("nothing to do");
        assertThat(seasonContests(key)).isEqualTo(1);
        long id = db.queryForObject("SELECT id FROM contest WHERE season_key = ?", Long.class, key);
        Answer seen = get(ADMIN, "/admin/lobby/contests/{id}", id);
        assertThat(seen.getStatus()).as(seen.getBody().toString()).isEqualTo(200);
        assertThat(seen.text("type")).isEqualTo("SEASON");
        assertThat(seen.text("status")).isEqualTo("RUNNING");
        assertThat(seen.text("name.en")).isEqualTo("Season " + key);
        assertThat(seen.text("name.ko")).isEqualTo("시즌 " + key);
        LocalDate first = LocalDate.parse("2026-12-21").plusDays(28L * (season - 1));
        assertThat(Instant.parse(seen.text("startsAt"))).as("the first game day of the season").isEqualTo(gameDay.start(first));
        assertThat(Instant.parse(seen.text("endsAt"))).as("28 game days").isEqualTo(gameDay.start(first.plusDays(28)));
        assertThat(seen.at("prizes.places")).hasSize(10);
        assertThat(seen.at("prizes.places.0").asLong()).isEqualTo(10_000);
        assertThat(seen.at("prizes.tiers.DIAMOND").asLong()).isEqualTo(5_000);
        assertThat(seen.at("prizes.box").isMissingNode()).as("no box by default").isTrue();
        assertThat(seen.at("prizeRows").asLong()).isZero();
        assertThat(engine.closeDue(clock.instant())).as("the season runs").isZero();
        Answer moved = put(ADMIN, "/admin/lobby/settings/season.first-day", "{'value': '2026-11-23', 'reason': 'only a test'}");
        assertThat(moved.errorCode()).isEqualTo("SETTING_WRONG_VALUE");
        assertThat(moved.text("error.message")).as("this check or the one of the guild data").contains("has a season already");
    }

    @Test
    void aSeasonClosesWhenNoGuildMatchOfItIsOpenPlacesByRatingThenWarsAndPaysTreasuriesBoxesAndTheNews() throws Exception {
        Team diamond = team();
        Team gold = team();
        Team goldFewer = team();
        Team silverGone = team();
        Team tooFew = team();
        Team disbanded = team();
        seasonRow(diamond, "S91", 1650, 12);
        seasonRow(gold, "S91", 1300, 20);
        seasonRow(goldFewer, "S91", 1300, 15);
        seasonRow(silverGone, "S91", 1200, 10);
        seasonRow(tooFew, "S91", 1700, 9);
        seasonRow(disbanded, "S91", 1800, 30);
        disband(disbanded);
        Instant now = clock.instant();
        Instant starts = now.minus(Duration.ofDays(10));
        Instant ends = now.minus(Duration.ofMinutes(1));
        long open = guildMatch("CREATED", true, ends.minus(Duration.ofMinutes(5)), null);
        long id = seasonContest("S91", PRIZES, starts, ends);
        rated(diamond, ends.minus(Duration.ofDays(2)), diamond.members.get(0), diamond.members.get(1));
        rated(diamond, ends.minus(Duration.ofDays(1)), diamond.members.get(1), diamond.members.get(2));
        notPlayed(diamond, ends.minus(Duration.ofDays(1)), diamond.members.get(3));
        rated(diamond, starts.minus(Duration.ofHours(1)), diamond.members.get(4)); // before the season
        unrated(diamond, ends.minus(Duration.ofDays(1)), diamond.members.get(4));

        engine.closeDue(now);
        assertThat(status(id)).as("a guild match made before the end is open: its result may still count").isEqualTo("RUNNING");
        db.update("UPDATE guild_match SET status = 'VOID' WHERE status IN ('CREATED', 'RESERVED') AND created_at < ?", utc(ends));
        engine.closeDue(now);
        assertThat(status(id)).isEqualTo("CLOSING");
        assertThat(db.queryForObject("SELECT status FROM guild_match WHERE id = ?", String.class, open)).isEqualTo("VOID");
        assertThat(places(id)).as("active, 10 ranked wars at least; by rating, then more wars")
                .containsExactly(diamond.guildId + " 1 1650", gold.guildId + " 2 1300", goldFewer.guildId + " 3 1300",
                        silverGone.guildId + " 4 1200");
        assertThat(prizeRows(id)).as("place and tier added up; the 4th: no place prize, no Silver prize, but the box")
                .containsExactly(diamond.guildId + " 1 1300 1", gold.guildId + " 2 600 1", goldFewer.guildId + " 3 100 1",
                        silverGone.guildId + " 4 0 1");
        engine.closeDue(now);
        assertThat(places(id)).as("closed once").hasSize(4);

        disband(silverGone);
        long before = treasury(diamond);
        events.clear();
        assertThat(engine.pay(now)).isEqualTo(4);
        assertThat(engine.pay(now)).as("paid once").isZero();
        assertThat(prizeRows(id)).as("the row of a guild that is gone says it got nothing").endsWith(silverGone.guildId + " 4 0 0");
        assertThat(treasury(diamond) - before).isEqualTo(1300);
        assertThat(treasury(gold)).isEqualTo(600);
        assertThat(treasury(goldFewer)).isEqualTo(100);
        assertThat(treasury(silverGone)).as("gone: nothing").isZero();
        assertThat(db.queryForList("SELECT CONCAT(reason, ' ', ref_id, ' ', delta) FROM guild_treasury_tx WHERE guild_id = ?"
                + " AND reason = 'CONTEST'", String.class, diamond.guildId)).containsExactly("CONTEST " + id + " 1300");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM contest_prize WHERE contest_id = ? AND paid_at IS NULL", Long.class, id))
                .isZero();
        assertThat(boxes(id)).as("the starters who played a rated war that ended in the season")
                .containsExactly(diamond.members.get(0) + " 50", diamond.members.get(1) + " 50", diamond.members.get(2) + " 50");
        Instant expires = Instant.parse(db.queryForObject("SELECT JSON_UNQUOTE(JSON_EXTRACT(payload, '$.expiresAt')) FROM outbox"
                + " WHERE type = 'ContestRewardIssued' AND JSON_EXTRACT(payload, '$.contestId') = ? LIMIT 1", String.class, id));
        assertThat(Duration.between(now, expires)).isEqualTo(Duration.ofDays(7));
        List<GuildNews.Notify> told = events.stream(GuildNews.Notify.class).filter(n -> n.getKind().equals("CONTEST_PRIZE"))
                .collect(Collectors.toList());
        assertThat(told).as("the three active guilds").hasSize(3);
        assertThat(told.get(0).getTo()).containsExactlyInAnyOrderElementsOf(diamond.members);
        ContestEngine.PrizeNotice notice = (ContestEngine.PrizeNotice) told.get(0).getData();
        assertThat(notice.getContestId()).isEqualTo(id);
        assertThat(notice.getPlace()).isEqualTo(1);
        assertThat(notice.getTreasuryBlue()).isEqualTo(1300);
        assertThat(notice.isBox()).isTrue();
        assertThat(((ContestEngine.PrizeNotice) told.get(1).getData()).isBox()).as("nobody of it played a rated war").isFalse();

        assertThat(engine.finish(now)).isEqualTo(1);
        assertThat(engine.finish(now)).isZero();
        assertThat(status(id)).isEqualTo("FINISHED");
        JsonNode news = json(db.queryForObject("SELECT payload FROM outbox WHERE type = 'SystemNewsRequested' AND aggregate_id = ?"
                + " AND destination = 'player'", String.class, -id));
        assertThat(news.get("sourceKey").asText()).isEqualTo("season-S91");
        assertThat(news.get("category").asText()).isEqualTo("EVENT");
        assertThat(news.at("/title/en").asText()).isEqualTo("Season S91: the results");
        assertThat(news.at("/title/ko").asText()).as("no Korean name: the English one").isEqualTo("Season S91: 결과");
        assertThat(news.at("/body/en").asText()).isEqualTo("1st [" + diamond.tag + "] Guild " + diamond.tag + " · 2nd [" + gold.tag
                + "] Guild " + gold.tag + " · 3rd [" + goldFewer.tag + "] Guild " + goldFewer.tag
                + ". The prizes are in the guild treasuries.");

        Answer standings = get(ADMIN, "/admin/lobby/contests/{id}/standings", id);
        assertThat(standings.getStatus()).as(standings.getBody().toString()).isEqualTo(200);
        assertThat(standings.getBody()).hasSize(4);
        assertThat(standings.at("0.guild.guildId").asLong()).isEqualTo(diamond.guildId);
        assertThat(standings.at("0.points").asLong()).isEqualTo(1650);
        assertThat(standings.at("0.rankedWars").asInt()).isEqualTo(12);
        assertThat(standings.text("0.tier")).isEqualTo("DIAMOND");
        assertThat(standings.at("0.treasuryBlue").asLong()).isEqualTo(1300);
        assertThat(standings.at("0.box").asBoolean()).isTrue();
        assertThat(standings.at("0.paidAt").isNull()).isFalse();
        assertThat(standings.at("3.guild.tag").isNull()).as("disbanded").isTrue();
        assertThat(standings.at("3.box").asBoolean()).isFalse();
        Answer details = get(ADMIN, "/admin/lobby/contests/{id}", id);
        assertThat(details.at("prizeRows").asLong()).isEqualTo(4);
        assertThat(details.at("prizesPaid").asLong()).isEqualTo(4);
        assertThat(change(id, "{'name': {'en': 'Late'}}").errorCode()).isEqualTo("CONTEST_ENDED");
        assertThat(cancel(id).errorCode()).isEqualTo("CONTEST_ENDED");
    }

    @Test
    void aSeasonClosesAtTheLatestHalfAnHourAfterItsEndAndASeasonWithoutPlacedGuildsHasItsNewsToo() throws Exception {
        Instant now = clock.instant();
        guildMatch("RESERVED", true, now.minus(Duration.ofHours(2)), null);
        long waits = seasonContest("S92", PRIZES, now.minus(Duration.ofDays(28)), now.minus(Duration.ofMinutes(29)));
        long late = seasonContest("S93", PRIZES, now.minus(Duration.ofDays(28)), now.minus(Duration.ofMinutes(30)));

        engine.run();
        assertThat(status(waits)).isEqualTo("RUNNING");
        assertThat(status(late)).as("closed, paid (nobody) and finished in one run").isEqualTo("FINISHED");
        JsonNode news = json(db.queryForObject("SELECT payload FROM outbox WHERE type = 'SystemNewsRequested' AND aggregate_id = ?",
                String.class, -late));
        assertThat(news.at("/body/en").asText()).isEqualTo("No guild was placed.");
        assertThat(news.at("/body/ko").asText()).isEqualTo("순위에 든 길드가 없습니다.");

        setting("contest.close-after-minutes", 0);
        engine.run();
        assertThat(status(waits)).isEqualTo("FINISHED");
    }

    @Test
    void anAdminListsChangesAndCancelsContestsWithAnAuditRowAndSeesTheStandingsOfARunningSeason() throws Exception {
        Instant now = clock.instant();
        Team high = team();
        Team low = team();
        seasonRow(high, "S94", 1420, 11);
        seasonRow(low, "S94", 1090, 30);
        long id = seasonContest("S94", PRIZES, now.minus(Duration.ofDays(3)), now.plus(Duration.ofDays(25)));
        long draft = db.queryForObject("SELECT MAX(id) FROM contest", Long.class) + 1;
        db.update("INSERT INTO contest (id, type, name, rules, prizes, stat_policy, starts_at, ends_at, status, created_at) VALUES"
                + " (?, 'POINTS', '{\"en\": \"Weekend\"}', '{}', '{\"places\": [5000]}', 'NORMAL', ?, ?, 'DRAFT', ?)", draft,
                utc(now.plus(Duration.ofDays(1))), utc(now.plus(Duration.ofDays(3))), utc(now));

        Answer list = get(ADMIN, "/admin/lobby/contests?limit=2");
        assertThat(list.getStatus()).as(list.getBody().toString()).isEqualTo(200);
        assertThat(list.at("items.0.contestId").asLong()).as("the newest first").isEqualTo(draft);
        assertThat(list.at("items.1.contestId").asLong()).isEqualTo(id);
        assertThat(list.at("items.1.prizeRows").isNull()).as("counted in the details only").isTrue();
        assertThat(get(ADMIN, "/admin/lobby/contests?limit=2&cursor={c}", list.at("nextCursor").asLong()).at("items.0.contestId")
                .asLong()).isLessThan(id);

        Answer standings = get(ADMIN, "/admin/lobby/contests/{id}/standings", id);
        assertThat(standings.getBody()).as("the order now, with the prize it would get").hasSize(2);
        assertThat(standings.at("0.guild.guildId").asLong()).isEqualTo(high.guildId);
        assertThat(standings.text("0.tier")).isEqualTo("PLATINUM");
        assertThat(standings.at("0.treasuryBlue").asLong()).as("1st place, no Platinum prize").isEqualTo(1000);
        assertThat(standings.at("0.paidAt").isNull()).isTrue();
        assertThat(standings.at("1.treasuryBlue").asLong()).as("2nd place; Bronze has no prize here").isEqualTo(500);

        Answer changed = change(id, "{'name': {'en': ' Big season ', 'ko': '큰 시즌'}, 'prizes': {'places': [7], 'tiers': {'GOLD': 5}}}");
        assertThat(changed.getStatus()).as(changed.getBody().toString()).isEqualTo(200);
        assertThat(changed.text("name.en")).isEqualTo("Big season");
        assertThat(changed.at("prizes.places.0").asLong()).isEqualTo(7);
        assertThat(changed.at("prizes.box").isMissingNode()).isTrue();
        assertThat(audit("CONTEST_UPDATE", id)).contains("Season S94", "Big season", "only a test");
        assertThat(change(id, "{'prizes': {'places': [-1]}}").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(change(id, "{'prizes': {'place': [1]}}").text("error.message")).contains("'place' isn't known");
        assertThat(change(id, "{'prizes': {'box': {}}}").text("error.message")).contains("gives nothing");
        assertThat(change(id, "{'name': {'ko': '시즌'}}").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(change(id, "{'name': {'en': 'A', 'de': 'B'}}").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(change(id, "{}").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(put(ADMIN, "/admin/lobby/contests/" + id, "{'name': {'en': 'X'}}").errorCode()).as("no reason")
                .isEqualTo("VALIDATION_FAILED");
        assertThat(change(draft, "{'prizes': {'tiers': {'GOLD': 5}}}").text("error.message")).contains("only in a season");

        Answer cancelled = cancel(id);
        assertThat(cancelled.getStatus()).as(cancelled.getBody().toString()).isEqualTo(200);
        assertThat(cancelled.text("status")).isEqualTo("CANCELLED");
        assertThat(audit("CONTEST_CANCEL", id)).contains("RUNNING");
        JsonNode news = json(db.queryForObject("SELECT payload FROM outbox WHERE type = 'SystemNewsRequested' AND aggregate_id = ?",
                String.class, -id));
        assertThat(news.get("sourceKey").asText()).isEqualTo("contest-" + id + "-cancel");
        assertThat(news.at("/title/en").asText()).isEqualTo("Big season: cancelled");
        assertThat(cancel(id).errorCode()).isEqualTo("CONTEST_ENDED");
        assertThat(get(ADMIN, "/admin/lobby/contests/{id}/standings", id).getBody()).isEmpty();
        assertThat(get(ADMIN, "/admin/lobby/contests/{id}", draft).at("publishedAt").isNull()).isTrue();
        assertThat(cancel(draft).text("status")).isEqualTo("CANCELLED");
        long somebody = player();
        assertThat(get(somebody, "/social/contests/{id}", draft).errorCode()).as("a cancelled draft is still nobody's business")
                .isEqualTo("CONTEST_NOT_FOUND");
        assertThat(ids(get(somebody, "/social/contests").at("ended"))).doesNotContain(draft);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM outbox WHERE aggregate_id = ?", Long.class, -draft))
                .as("a draft nobody saw: no news").isZero();
        Answer none = get(ADMIN, "/admin/lobby/contests/{id}", 999_999_999L);
        assertThat(none.getStatus()).isEqualTo(404);
        assertThat(none.errorCode()).isEqualTo("CONTEST_NOT_FOUND");
        assertThat(get(1L, "/admin/lobby/contests").getStatus()).as("admins only").isEqualTo(403);
    }

    @Test
    void playersSeeTheContestsWithoutDraftsAndTheirGuildsPlaceAlsoWithoutEnoughWars() throws Exception {
        Instant now = clock.instant();
        Team first = team();
        Team second = team();
        Team few = team();
        long loner = player();
        seasonRow(first, "S95", 1500, 20);
        seasonRow(second, "S95", 1450, 12);
        seasonRow(few, "S95", 1600, 3);
        seasonRow(first, "S96", 1500, 20);
        long running = seasonContest("S95", PRIZES, now.minus(Duration.ofDays(5)), now.plus(Duration.ofDays(20)));
        long ended = seasonContest("S96", PRIZES, now.minus(Duration.ofDays(28)), now.minus(Duration.ofMinutes(31)));
        long coming = contest("TOURNAMENT", "REGISTRATION", now.plus(Duration.ofDays(2)));
        long draft = contest("POINTS", "DRAFT", now.plus(Duration.ofDays(1)));
        long cancelled = contest("POINTS", "CANCELLED", now.minus(Duration.ofDays(1)));
        long cancelledSeason = seasonContest("S98", PRIZES, now.minus(Duration.ofDays(2)), now.plus(Duration.ofDays(26)));
        db.update("UPDATE contest SET status = 'CANCELLED' WHERE id = ?", cancelledSeason);
        engine.run();
        assertThat(status(ended)).isEqualTo("FINISHED");
        long closing = contest("POINTS", "CLOSING", now.minus(Duration.ofDays(2)));
        List<Long> later = new ArrayList<>();
        for (int i = 0; i < 11; i++) { // ended contests that end after all others of these tests: the list has the last 10
            later.add(0, contest("POINTS", "CANCELLED", now.plus(Duration.ofDays(400)).plus(Duration.ofHours(i))));
        }

        Answer list = get(loner, "/social/contests");
        assertThat(list.getStatus()).as(list.getBody().toString()).isEqualTo(200);
        assertThat(ids(list.at("running"))).as("also while the prizes are paid").contains(running, closing)
                .doesNotContain(draft, coming, ended);
        assertThat(ids(list.at("coming"))).contains(coming).doesNotContain(draft);
        assertThat(ids(list.at("ended"))).as("the last end first").containsExactlyElementsOf(later.subList(0, 10));
        assertThat(get(loner, "/social/contests/{id}", cancelled).text("contest.status")).isEqualTo("CANCELLED");
        assertThat(list.at("running").findValues("name").get(0).has("en")).isTrue();

        Answer view = get(first.members.get(3), "/social/contests/{id}", running);
        assertThat(view.getStatus()).as(view.getBody().toString()).isEqualTo(200);
        assertThat(view.text("contest.seasonKey")).isEqualTo("S95");
        assertThat(view.at("prizes.places.0").asLong()).isEqualTo(1000);
        assertThat(view.at("standings")).as("10 ranked wars at least").hasSize(2);
        assertThat(view.at("standings.0.guild.guildId").asLong()).isEqualTo(first.guildId);
        assertThat(view.at("standings.0.paidAt").isNull()).isTrue();
        assertThat(view.at("myGuild.place").asInt()).isEqualTo(1);
        assertThat(view.text("myGuild.tier")).isEqualTo("PLATINUM");
        assertThat(view.at("myGuild.treasuryBlue").asLong()).as("1st place; no Platinum prize here").isEqualTo(1000);
        assertThat(view.at("myGuild.box").asBoolean()).isTrue();
        assertThat(view.at("myGuild.warsNeeded").asInt()).isZero();
        Answer fewer = get(few.members.get(0), "/social/contests/{id}", running);
        assertThat(fewer.at("myGuild.place").isNull()).isTrue();
        assertThat(fewer.at("myGuild.points").asLong()).isEqualTo(1600);
        assertThat(fewer.at("myGuild.rankedWars").asInt()).isEqualTo(3);
        assertThat(fewer.at("myGuild.warsNeeded").asInt()).isEqualTo(7);
        assertThat(get(loner, "/social/contests/{id}", running).at("myGuild").isNull()).as("no guild").isTrue();

        db.update("UPDATE guild_points SET rating = 1700 WHERE guild_id = ? AND period_key = 'S95'", second.guildId);
        assertThat(get(loner, "/social/contests/{id}", running).at("standings.0.guild.guildId").asLong()).as("read 30 s ago")
                .isEqualTo(first.guildId);
        clock.goForward(Duration.ofSeconds(31));
        Answer fresh = get(first.members.get(0), "/social/contests/{id}", running);
        assertThat(fresh.at("standings.0.guild.guildId").asLong()).isEqualTo(second.guildId);
        assertThat(fresh.at("myGuild.place").asInt()).isEqualTo(2);
        assertThat(fresh.at("myGuild.treasuryBlue").asLong()).isEqualTo(500);

        Answer done = get(first.members.get(1), "/social/contests/{id}", ended);
        assertThat(done.at("standings")).hasSize(1);
        assertThat(done.at("myGuild.place").asInt()).isEqualTo(1);
        assertThat(done.at("myGuild.treasuryBlue").asLong()).isEqualTo(1000);
        assertThat(done.at("myGuild.paidAt").isNull()).isFalse();
        assertThat(get(second.members.get(0), "/social/contests/{id}", ended).at("myGuild.place").isNull()).as("not placed").isTrue();
        assertThat(get(loner, "/social/contests/{id}", cancelled).at("standings")).isEmpty();
        Answer gone = get(first.members.get(0), "/social/contests/{id}", cancelledSeason);
        assertThat(gone.at("standings")).isEmpty();
        assertThat(gone.at("myGuild").isNull()).isTrue();

        setting("contest.season-min-wars", 3);
        assertThat(get(few.members.get(0), "/social/contests/{id}", running).at("myGuild.place").asInt())
                .as("a new minimum of wars: read again at once; after the 1700 of the second").isEqualTo(2);

        long far = seasonContest("S97", PRIZES, now.minus(Duration.ofDays(5)), now.plus(Duration.ofDays(20)));
        for (int i = 0; i < 100; i++) {
            db.update("INSERT INTO guild (name, tag, status, leader_id, member_count, created_at) VALUES (?, ?, 'ACTIVE', 0, 1, ?)",
                    "Filler " + i + " " + far, null, utc(now));
            long filler = db.queryForObject("SELECT MAX(id) FROM guild", Long.class);
            // a leader row of its own (a made-up account), so the nightly check of the other tests finds nothing wrong
            db.update("UPDATE guild SET leader_id = ? WHERE id = ?", -filler, filler);
            db.update("INSERT INTO guild_member (account_id, guild_id, role, joined_at) VALUES (?, ?, 'LEADER', ?)", -filler, filler,
                    utc(now));
            db.update("INSERT INTO guild_points (guild_id, period_key, points, ranked_wars, rating) VALUES (?, 'S97', 0, 20, ?)", filler,
                    1900 + i);
        }
        seasonRow(first, "S97", 1500, 20);
        Answer beyond = get(first.members.get(2), "/social/contests/{id}", far);
        assertThat(beyond.at("standings")).hasSize(100);
        assertThat(beyond.at("myGuild.place").asInt()).as("beyond the first 100, from the order in memory").isEqualTo(101);
        assertThat(beyond.at("myGuild.treasuryBlue").asLong()).as("no place prize, no Platinum prize").isZero();
        assertThat(get(loner, "/social/contests/{id}", draft).errorCode()).isEqualTo("CONTEST_NOT_FOUND");
        assertThat(get(loner, "/social/contests/{id}", 999_999_999L).getStatus()).isEqualTo(404);
        db.update("UPDATE contest SET status = 'CANCELLED' WHERE id = ?", coming); // no seating for it in the engine runs of later tests
    }

    // ---------------------------------------------------------------- helpers

    private static final class Team {
        final long guildId;
        final String tag;
        final List<Long> members;

        Team(long guildId, String tag, List<Long> members) {
            this.guildId = guildId;
            this.tag = tag;
            this.members = members;
        }
    }

    /** A new guild with its leader and four members. */
    private Team team() throws Exception {
        long leader = player();
        db.update("UPDATE player_card SET level = 10 WHERE account_id = ?", leader);
        String tag = "C" + NEXT_TAG.incrementAndGet();
        Answer created = post(leader, "/social/guilds", "{'name': 'Guild " + tag + "', 'tag': '" + tag + "', 'joinPolicy': 'OPEN'}");
        assertThat(created.getStatus()).as(created.getBody().toString()).isEqualTo(200);
        long guildId = created.at("guild.guildId").asLong();
        List<Long> members = new ArrayList<>(Arrays.asList(leader));
        for (int i = 0; i < 4; i++) {
            long account = player();
            Answer joined = post(account, "/social/guilds/{id}/join-requests", null, guildId);
            assertThat(joined.at("joined").asBoolean()).as(joined.getBody().toString()).isTrue();
            members.add(account);
        }
        return new Team(guildId, tag, members);
    }

    private void disband(Team team) throws Exception {
        Answer gone = post(ADMIN, "/admin/lobby/guilds/{id}/disband", "{'reason': 'only a test'}", team.guildId);
        assertThat(gone.getStatus()).as(gone.getBody().toString()).isEqualTo(200);
    }

    private void seasonRow(Team team, String season, int rating, int rankedWars) {
        db.update("INSERT INTO guild_points (guild_id, period_key, points, ranked_wars, rating) VALUES (?, ?, ?, ?, ?)", team.guildId,
                season, rankedWars * 30, rankedWars, rating);
    }

    private long seasonContest(String key, String prizes, Instant starts, Instant ends) {
        db.update("INSERT INTO contest (type, season_key, name, rules, prizes, stat_policy, starts_at, ends_at, status, created_at,"
                + " published_at) VALUES ('SEASON', ?, ?, '{}', ?, 'NORMAL', ?, ?, 'RUNNING', ?, ?)", key,
                "{\"en\": \"Season " + key + "\"}", prizes.replace('\'', '"'), utc(starts), utc(ends), utc(starts), utc(starts));
        return db.queryForObject("SELECT id FROM contest WHERE season_key = ?", Long.class, key);
    }

    /** A guild match of the RANKED kind; @return its id */
    private long guildMatch(String status, boolean rated, Instant createdAt, Instant endedAt) {
        db.update("INSERT INTO guild_match (kind, players_per_side, rule_set, rated, paid, status, ended_at, created_at)"
                + " VALUES ('RANKED', 5, 'KILLS', ?, ?, ?, ?, ?)", rated, rated, status, endedAt == null ? null : utc(endedAt),
                utc(createdAt));
        return db.queryForObject("SELECT MAX(id) FROM guild_match", Long.class);
    }

    private void rated(Team team, Instant endedAt, Long... played) {
        war(team, true, endedAt, true, played);
    }

    private void unrated(Team team, Instant endedAt, Long... played) {
        war(team, false, endedAt, true, played);
    }

    private void notPlayed(Team team, Instant endedAt, Long... starters) {
        war(team, true, endedAt, false, starters);
    }

    /** A finished war of the team on Blue with these starters. */
    private void war(Team team, boolean rated, Instant endedAt, boolean played, Long... starters) {
        long id = guildMatch("FINISHED", rated, endedAt.minus(Duration.ofMinutes(10)), endedAt);
        db.update("INSERT INTO guild_match_side (guild_match_id, team, guild_id) VALUES (?, 1, ?)", id, team.guildId);
        for (Long account : starters) {
            db.update("INSERT INTO guild_match_player (guild_match_id, account_id, team, played) VALUES (?, ?, 1, ?)", id, account, played);
        }
    }

    /** A contest of another type (not a season), made a minute ago and published unless a draft. @return its id */
    private long contest(String type, String status, Instant starts) {
        String made = utc(clock.instant().minus(Duration.ofMinutes(1)));
        db.update("INSERT INTO contest (type, name, rules, prizes, stat_policy, starts_at, ends_at, status, created_at, published_at)"
                + " VALUES (?, '{\"en\": \"Weekend\"}', '{}', '{\"places\": [5000]}', 'NORMAL', ?, ?, ?, ?, ?)", type, utc(starts),
                utc(starts.plus(Duration.ofDays(2))), status, made, status.equals("DRAFT") ? null : made);
        return db.queryForObject("SELECT MAX(id) FROM contest", Long.class);
    }

    private static List<Long> ids(JsonNode cards) {
        List<Long> ids = new ArrayList<>();
        cards.forEach(c -> ids.add(c.get("contestId").asLong()));
        return ids;
    }

    private String status(long contestId) {
        return db.queryForObject("SELECT status FROM contest WHERE id = ?", String.class, contestId);
    }

    private long seasonContests(String key) {
        return db.queryForObject("SELECT COUNT(*) FROM contest WHERE season_key = ?", Long.class, key);
    }

    /** "guild place points" */
    private List<String> places(long contestId) {
        return db.queryForList("SELECT CONCAT(guild_id, ' ', final_place, ' ', points) FROM contest_entry WHERE contest_id = ?"
                + " ORDER BY final_place", String.class, contestId);
    }

    /** "guild place blue box" */
    private List<String> prizeRows(long contestId) {
        return db.queryForList("SELECT CONCAT(guild_id, ' ', place, ' ', treasury_blue, ' ', box_reward IS NOT NULL) FROM contest_prize"
                + " WHERE contest_id = ? ORDER BY place", String.class, contestId);
    }

    /** "account blue" of the box events to player-service */
    private List<String> boxes(long contestId) {
        return db.queryForList("SELECT CONCAT(aggregate_id, ' ', JSON_EXTRACT(payload, '$.reward.blue')) FROM outbox"
                + " WHERE type = 'ContestRewardIssued' AND destination = 'player' AND JSON_EXTRACT(payload, '$.contestId') = ?"
                + " ORDER BY aggregate_id", String.class, contestId);
    }

    private long treasury(Team team) {
        return db.queryForObject("SELECT treasury_blue FROM guild WHERE id = ?", Long.class, team.guildId);
    }

    private String audit(String action, long contestId) {
        return db.queryForObject("SELECT CONCAT(reason, ' ', details) FROM admin_audit WHERE action = ? AND target_type = 'CONTEST'"
                + " AND target_id = ?", String.class, action, String.valueOf(contestId));
    }

    private Answer change(long contestId, String body) throws Exception {
        String rest = body.substring(1).trim();
        return put(ADMIN, "/admin/lobby/contests/" + contestId, "{'reason': 'only a test'" + (rest.equals("}") ? "" : ", ") + rest);
    }

    private Answer cancel(long contestId) throws Exception {
        return post(ADMIN, "/admin/lobby/contests/{id}/cancel", "{'reason': 'only a test'}", contestId);
    }

    private JsonNode json(String text) throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(text);
    }

    private static String utc(Instant moment) {
        return moment.toString().replace('T', ' ').replace("Z", "");
    }
}
