package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.lobby.contest.application.ContestEngine;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Points events (guild-battles.md §5.2, D185): the admin's draft, its checks, the publish with its news post, the change of a draft
 * and of a running event; the points of guild members' lives (ResultRecorded) inside the window, of the counted modes, of members for
 * 24 h, the guild's best members; the standings of active guilds and my guild's place, also beyond the first 100; the close 10 min
 * after the window, the prizes, the boxes for the players with points, the end; lives at once. Every test ends its contests
 * (FINISHED or CANCELLED), so the engine runs of the other tests find nothing of them.
 */
class ContestPointsTest extends ApiTest {

    private static final AtomicInteger NEXT_TAG = new AtomicInteger(500);
    private static final String RULES = "{'modes': ['TEAMS2', 'DOMINATION'], 'perKill': 10, 'perWin': 50, 'perThousandScore': 1,"
            + " 'topMembers': 2}";

    @Autowired
    ContestEngine engine;

    @AfterEach
    void contestsOff() throws Exception {
        setting("contest.enabled", 0);
    }

    @Test
    void anAdminMakesADraftChangesItAndPublishesItWithItsNewsPost() throws Exception {
        Instant now = clock.instant();
        Instant starts = now.plus(Duration.ofHours(2));
        Instant ends = starts.plus(Duration.ofDays(2));
        assertThat(create("TOURNAMENT", RULES, null, starts, ends).at("error.message").asText()).contains("A tournament needs");
        assertThat(create("SEASON", RULES, null, starts, ends).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(create("POINTS", RULES, null, starts, starts.plus(Duration.ofDays(15))).at("error.message").asText())
                .contains("at most 14 days");
        assertThat(create("POINTS", RULES, null, now.minus(Duration.ofDays(2)), now.minus(Duration.ofMinutes(1))).at("error.message")
                .asText()).contains("The window is over");
        assertThat(create("POINTS", RULES, null, ends, starts).at("error.message").asText()).contains("endsAt comes after startsAt");
        assertThat(create("POINTS", "{'modes': ['FFA'], 'perKill': 10}", null, starts, ends).at("error.message").asText())
                .contains("rules.modes");
        assertThat(create("POINTS", "{'modes': ['TAG'], 'perKill': 0}", null, starts, ends).at("error.message").asText())
                .contains("nothing would count");
        assertThat(create("POINTS", "{'modes': ['TAG'], 'perKills': 1}", null, starts, ends).at("error.message").asText())
                .contains("'perKills' isn't known");
        assertThat(create("POINTS", RULES, "{'places': [100], 'tiers': {'GOLD': 5}}", starts, ends).at("error.message").asText())
                .contains("only in a season");
        Answer tooHigh = post(ADMIN, "/admin/lobby/contests", body("POINTS", RULES, null, starts, ends).replace("'reason'",
                "'minGuildLevel': 21, 'reason'"));
        assertThat(tooHigh.at("error.message").asText()).contains("minGuildLevel: 1 to 20");

        Answer made = create("POINTS", "{'modes': ['TAG'], 'perKill': 5}", null, starts, ends);
        assertThat(made.getStatus()).as(made.getBody().toString()).isEqualTo(200);
        long id = made.at("contestId").asLong();
        assertThat(made.text("status")).isEqualTo("DRAFT");
        assertThat(made.at("publishedAt").isNull()).isTrue();
        assertThat(made.at("rules")).as("in its normal form").isEqualTo(new ObjectMapper().readTree(
                "{\"modes\":[\"TAG\"],\"perKill\":5,\"perWin\":0,\"perThousandScore\":0,\"topMembers\":10}"));
        assertThat(made.at("prizes.places").toString()).as("the default prizes")
                .isEqualTo("[5000,3000,2000,1000,1000,1000,1000,1000,1000,1000]");
        assertThat(made.at("minGuildLevel").asInt()).isEqualTo(1);
        assertThat(audit("CONTEST_CREATE", id)).startsWith("only a test ").contains("\"type\": \"POINTS\"");
        long player = player();
        assertThat(get(player, "/social/contests/{id}", id).errorCode()).as("a draft is hidden").isEqualTo("CONTEST_NOT_FOUND");

        Answer changed = change(id, "{'rules': " + RULES + ", 'minGuildLevel': 2, 'startsAt': '" + now.minus(Duration.ofHours(1))
                + "'}");
        assertThat(changed.getStatus()).as(changed.getBody().toString()).isEqualTo(200);
        assertThat(changed.at("rules.topMembers").asInt()).isEqualTo(2);
        assertThat(changed.at("minGuildLevel").asInt()).isEqualTo(2);
        assertThat(Instant.parse(changed.text("startsAt"))).isEqualTo(now.minus(Duration.ofHours(1)));
        assertThat(change(id, "{'endsAt': '" + now.plus(Duration.ofDays(14)) + "'}").at("error.message").asText())
                .as("with the start kept: 14 days and an hour").contains("at most 14 days");
        assertThat(audit("CONTEST_UPDATE", id)).contains("\"minGuildLevel\": 1").contains("\"topMembers\": 2");

        assertThat(publish(id).errorCode()).as("contests are off").isEqualTo("CONTEST_OFF");
        setting("contest.enabled", 1);
        Answer published = publish(id);
        assertThat(published.getStatus()).as(published.getBody().toString()).isEqualTo(200);
        assertThat(published.text("status")).isEqualTo("RUNNING");
        assertThat(Instant.parse(published.text("publishedAt"))).isAfterOrEqualTo(now).isBeforeOrEqualTo(clock.instant());
        Instant countsFrom = Instant.parse(published.text("startsAt"));
        assertThat(countsFrom).as("a start in the past: the next whole minute 10 s ahead").isAfterOrEqualTo(now.plusSeconds(10))
                .isBefore(clock.instant().plusSeconds(71));
        assertThat(countsFrom.getEpochSecond() % 60).isZero();
        assertThat(publish(id).errorCode()).isEqualTo("CONTEST_NOT_DRAFT");
        assertThat(audit("CONTEST_PUBLISH", id)).contains("\"status\": \"DRAFT\"", "\"countsFrom\": \"" + countsFrom);
        assertThat(news("contest-" + id + "-open")).as("en title, ko title, en body, expireAt").containsExactly("Weekend " + id,
                "주말", countsFrom.toString().substring(0, 16).replace('T', ' ') + " – " + ends.toString().substring(0, 16).replace('T', ' ')
                        + " UTC. Guild points for kills, wins, score in 2 Teams, Domination. The best 2 members of each guild count.",
                ends.toString());

        assertThat(change(id, "{'rules': {'modes': ['TAG'], 'perKill': 1}}").errorCode()).as("published: no new rules")
                .isEqualTo("CONTEST_NOT_DRAFT");
        assertThat(change(id, "{'startsAt': '" + now + "'}").errorCode()).isEqualTo("CONTEST_NOT_DRAFT");
        Answer renamed = change(id, "{'name': {'en': 'Big weekend'}, 'prizes': {'places': [100]}}");
        assertThat(renamed.getStatus()).as(renamed.getBody().toString()).isEqualTo(200);
        assertThat(renamed.text("name.en")).isEqualTo("Big weekend");
        Answer seen = get(player, "/social/contests/{id}", id);
        assertThat(seen.getStatus()).as(seen.getBody().toString()).isEqualTo(200);
        assertThat(seen.text("contest.status")).isEqualTo("RUNNING");
        assertThat(seen.at("standings")).isEmpty();
        assertThat(seen.at("myGuild").isNull()).as("in no guild").isTrue();
        assertThat(seen.at("myPoints").asLong()).isZero();
        assertThat(ids(get(player, "/social/contests").at("coming"))).as("it starts at the next minute").contains(id);

        long over = create("POINTS", RULES, null, now.minus(Duration.ofHours(1)), now.plus(Duration.ofMinutes(5))).at("contestId")
                .asLong();
        clock.goForward(Duration.ofMinutes(6));
        assertThat(publish(over).at("error.message").asText()).contains("Its window is over");
        assertThat(cancel(over).getStatus()).isEqualTo(200);
        assertThat(news("contest-" + over + "-cancel")).as("a draft nobody saw: no news").isEmpty();
        assertThat(cancel(id).getStatus()).isEqualTo(200);
        assertThat(news("contest-" + id + "-cancel")).hasSize(4);
        assertThat(db.queryForObject("SELECT JSON_UNQUOTE(JSON_EXTRACT(payload, '$.ends[0]')) FROM outbox WHERE type ="
                + " 'SystemNewsRequested' AND JSON_UNQUOTE(JSON_EXTRACT(payload, '$.sourceKey')) = ?", String.class, "contest-" + id
                + "-cancel")).as("the post of the start ends with the cancel").isEqualTo("contest-" + id + "-open");
    }

    @Test
    void theLivesOfMembersMakeTheGuildsPointsAndTheCloseGivesThePrizesByPlace() throws Exception {
        Team first = team();
        Team second = team();
        Team gone = team();
        long newcomer = player();
        Answer joined = post(newcomer, "/social/guilds/{id}/join-requests", null, first.guildId);
        assertThat(joined.at("joined").asBoolean()).as(joined.getBody().toString()).isTrue();
        setting("contest.enabled", 1);
        Instant now = clock.instant();
        Instant ends = now.plus(Duration.ofHours(1));
        db.update("INSERT INTO contest (type, name, rules, prizes, stat_policy, starts_at, ends_at, status, created_at) VALUES"
                + " ('POINTS', '{\"en\": \"Broken\"}', '{}', '{}', 'NORMAL', ?, ?, 'RUNNING', ?)", utc(now.minus(Duration.ofHours(1))),
                utc(ends), utc(now));
        long broken = db.queryForObject("SELECT MAX(id) FROM contest", Long.class);
        long id = event(RULES, "{'places': [1000, 500], 'box': {'blue': 20}}", now.minus(Duration.ofHours(1)), ends, 1);
        long two = event("{'modes': ['TEAMS2'], 'perKill': 1}", null, now.minus(Duration.ofHours(1)), ends, 1);
        long higher = event("{'modes': ['TAG'], 'perKill': 10}", "{'places': [1000]}", now.minus(Duration.ofHours(1)), ends, 5);
        Instant start = startOf(id);
        Instant in = clock.instant(); // after the start of all three
        String firstExp = exp(first.guildId);

        long a1 = first.members.get(1);
        long a2 = first.members.get(2);
        String once = life(a1, "TEAMS2", 3, 2500, first.guildId, in);
        assertDone(events(once));
        assertDone(events(once));
        assertDone(events(finalLife(a1, 1, true, true, first.guildId, in), life(a2, "TEAMS2", 5, 900, first.guildId, in),
                life(first.members.get(3), "TEAMS4", 9, 0, first.guildId, in), life(first.members.get(4), "FFA", 9, 0, first.guildId, in),
                life(newcomer, "TEAMS2", 10, 0, first.guildId, in), life(first.members.get(0), "TEAMS2", 2, 0, first.guildId, start),
                friendly(first.members.get(0), 10, first.guildId, in),
                life(first.members.get(0), "TEAMS2", 10, 0, first.guildId, now.minus(Duration.ofHours(2))),
                life(first.members.get(0), "TEAMS2", 10, 0, first.guildId, ends),
                life(second.members.get(1), "TEAMS2", 20, 0, second.guildId, in),
                life(second.members.get(2), "TEAMS2", 20, 0, first.guildId, in),
                life(gone.members.get(1), "DOMINATION", 30, 0, gone.guildId, in)));
        assertThat(scores(id)).as("30 + 2 + (10 + 50) once; 50; the leader's 20 at the start; the newcomer, other modes, a friendly"
                + " match, outside the window and a ticket of another guild count nothing").containsExactly(a1 + " " + first.guildId
                        + " 92", a2 + " " + first.guildId + " 50", first.members.get(0) + " " + first.guildId + " 20",
                second.members.get(1) + " " + second.guildId + " 200", gone.members.get(1) + " " + gone.guildId + " 300");
        assertThat(entries(id)).as("the best two members").containsExactly(gone.guildId + " 300", second.guildId + " 200",
                first.guildId + " 142");
        assertThat(entries(two)).as("the same lives by other rules; the leader's life came before its start")
                .containsExactly(second.guildId + " 20", first.guildId + " 8");
        assertThat(entries(higher)).as("level 5 needed").isEmpty();
        assertThat(entries(broken)).as("rules that can't be read: skipped").isEmpty();
        assertThat(exp(first.guildId)).as("the guild exp of the same lives went on").isNotEqualTo(firstExp);

        assertThat(cancel(two).getStatus()).isEqualTo(200);
        assertDone(events(life(first.members.get(3), "TEAMS2", 1, 0, first.guildId, in)));
        assertThat(entries(two)).as("cancelled: nothing counts any more").containsExactly(second.guildId + " 20", first.guildId + " 8");
        assertThat(entries(id)).as("10 points, not among the best two").contains(first.guildId + " 142");
        db.update("UPDATE guild SET level = 5 WHERE id = ?", second.guildId);
        assertDone(events(life(second.members.get(1), "TAG", 1, 0, second.guildId, in)));
        assertThat(entries(higher)).as("a guild that reaches the level counts from then on").containsExactly(second.guildId + " 10");

        // a1 moves to the second guild: their points stay with the first, and their new lives count for nobody
        db.update("UPDATE guild_member SET guild_id = ?, joined_at = joined_at - INTERVAL 1 HOUR WHERE account_id = ?", second.guildId,
                a1);
        db.update("UPDATE guild SET member_count = member_count - 1 WHERE id = ?", first.guildId);
        db.update("UPDATE guild SET member_count = member_count + 1 WHERE id = ?", second.guildId);
        assertDone(events(life(a1, "TEAMS2", 50, 0, second.guildId, in)));
        assertThat(entries(id)).containsExactly(gone.guildId + " 300", second.guildId + " 200", first.guildId + " 142");

        disband(gone);
        Answer standings = get(ADMIN, "/admin/lobby/contests/{id}/standings", id);
        assertThat(standings.getBody()).as("a guild that is gone has no place").hasSize(2);
        assertThat(standings.at("0.guild.guildId").asLong()).isEqualTo(second.guildId);
        assertThat(standings.at("0.treasuryBlue").asLong()).isEqualTo(1000);
        assertThat(standings.at("0.box").asBoolean()).isTrue();
        assertThat(standings.at("1.points").asLong()).isEqualTo(142);
        assertThat(standings.at("1.tier").isNull()).isTrue();
        Answer view = get(a2, "/social/contests/{id}", id);
        assertThat(view.at("standings")).hasSize(2);
        assertThat(view.at("myGuild.place").asInt()).isEqualTo(2);
        assertThat(view.at("myGuild.points").asLong()).isEqualTo(142);
        assertThat(view.at("myGuild.treasuryBlue").asLong()).isEqualTo(500);
        assertThat(view.at("myGuild.warsNeeded").isNull()).isTrue();
        assertThat(view.at("myPoints").asLong()).isEqualTo(50);
        assertThat(get(a1, "/social/contests/{id}", id).at("myPoints").asLong()).as("for the first guild").isEqualTo(92);

        engine.closeDue(ends.plus(Duration.ofMinutes(9)));
        assertThat(status(id)).as("late results may still come").isEqualTo("RUNNING");
        assertDone(events(life(a2, "TEAMS2", 1, 0, first.guildId, in)));
        assertThat(entries(id)).as("a life of the window that came late").contains(first.guildId + " 152");
        engine.closeDue(ends.plus(Duration.ofMinutes(10)));
        assertThat(status(id)).isEqualTo("CLOSING");
        assertThat(places(id)).containsExactly(gone.guildId + " out", second.guildId + " 1", first.guildId + " 2");
        assertDone(events(life(a2, "TEAMS2", 10, 0, first.guildId, in)));
        assertThat(entries(id)).as("closed: nothing counts any more").contains(first.guildId + " 152");
        long before = treasury(first.guildId);
        engine.pay(ends.plus(Duration.ofMinutes(10)));
        engine.finish(ends.plus(Duration.ofMinutes(10)));
        assertThat(status(id)).isEqualTo("FINISHED");
        assertThat(treasury(first.guildId) - before).isEqualTo(500);
        assertThat(boxes(id)).as("the players with points of a placed guild, a1 for the first guild").containsExactlyInAnyOrder(
                first.members.get(0), a1, a2, first.members.get(3), second.members.get(1));
        assertThat(news("contest-" + id + "-end").get(2)).startsWith("1st [" + second.tag + "] ");
        assertThat(get(a2, "/social/contests/{id}", id).at("myGuild.place").asInt()).isEqualTo(2);
        assertThat(get(a2, "/social/contests/{id}", id).at("standings")).hasSize(2);
        assertThat(status(higher)).isEqualTo("FINISHED");
        assertThat(places(higher)).containsExactly(second.guildId + " 1");
        assertThat(status(broken)).as("its close doesn't read the rules").isEqualTo("FINISHED");
    }

    @Test
    void livesThatArriveAtOnceLoseNothing() throws Exception {
        Team team = team();
        setting("contest.enabled", 1);
        Instant now = clock.instant();
        long id = event("{'modes': ['TEAMS2'], 'perKill': 1}", null, now.minus(Duration.ofHours(1)), now.plus(Duration.ofHours(1)), 1);
        Instant in = clock.instant();
        List<Answer> answers = parallel(10, i -> () -> events(life(team.members.get(i % 5), "TEAMS2", i + 1, 0, team.guildId, in)));
        answers.forEach(ApiTest::assertDone);
        assertThat(entries(id)).as("1 + 2 + … + 10, two lives of each member").containsExactly(team.guildId + " 55");
        assertThat(scores(id)).hasSize(5);
        assertThat(cancel(id).getStatus()).isEqualTo(200);
    }

    @Test
    void beyondTheFirst100MyGuildsPlaceIsCountedAndTiesGoToTheOlderGuild() throws Exception {
        Team older = team();
        Team mine = team();
        setting("contest.enabled", 1);
        Instant now = clock.instant();
        long id = event(RULES, "{'places': [1000]}", now.minus(Duration.ofHours(1)), now.plus(Duration.ofHours(1)), 1);
        List<Long> fillers = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            db.update("INSERT INTO guild (name, tag, status, leader_id, member_count, created_at) VALUES (?, ?, 'ACTIVE', 0, 1, ?)",
                    "Points filler " + i + " " + id, null, utc(now));
            long filler = db.queryForObject("SELECT MAX(id) FROM guild", Long.class);
            // a leader row of its own (a made-up account), so the nightly check of the other tests finds nothing wrong
            db.update("UPDATE guild SET leader_id = ? WHERE id = ?", -filler, filler);
            db.update("INSERT INTO guild_member (account_id, guild_id, role, joined_at) VALUES (?, ?, 'LEADER', ?)", -filler, filler,
                    utc(now));
            entry(id, filler, 2000 + i);
            fillers.add(filler);
        }
        entry(id, older.guildId, 1000);
        entry(id, mine.guildId, 1000);
        Answer view = get(mine.members.get(0), "/social/contests/{id}", id);
        assertThat(view.at("standings")).hasSize(100);
        assertThat(view.at("standings.0.guild.guildId").asLong()).isEqualTo(fillers.get(99));
        assertThat(view.at("myGuild.place").asInt()).as("100 with more points, then the older guild").isEqualTo(102);
        assertThat(view.at("myGuild.treasuryBlue").asLong()).isZero();
        assertThat(get(older.members.get(0), "/social/contests/{id}", id).at("myGuild.place").asInt()).isEqualTo(101);
        assertThat(cancel(id).getStatus()).isEqualTo(200);
        assertThat(get(mine.members.get(0), "/social/contests/{id}", id).at("standings")).as("cancelled").isEmpty();
        for (long filler : fillers) { // so the guild lists of the other tests don't have them
            db.update("DELETE FROM guild_member WHERE guild_id = ?", filler);
            db.update("DELETE FROM guild WHERE id = ?", filler);
        }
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

    /** A new guild with its leader and four members, all members for 25 hours. */
    private Team team() throws Exception {
        long leader = player();
        db.update("UPDATE player_card SET level = 10 WHERE account_id = ?", leader);
        String tag = "P" + NEXT_TAG.incrementAndGet();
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
        db.update("UPDATE guild_member SET joined_at = joined_at - INTERVAL 25 HOUR WHERE guild_id = ?", guildId);
        return new Team(guildId, tag, members);
    }

    private void disband(Team team) throws Exception {
        Answer done = post(ADMIN, "/admin/lobby/guilds/{id}/disband", "{'reason': 'only a test'}", team.guildId);
        assertThat(done.getStatus()).as(done.getBody().toString()).isEqualTo(200);
    }

    private String body(String type, String rules, String prizes, Instant starts, Instant ends) {
        return "{'type': '" + type + "', 'name': {'en': 'Weekend', 'ko': '주말'}, 'rules': " + rules
                + (prizes == null ? "" : ", 'prizes': " + prizes) + ", 'startsAt': '" + starts + "', 'endsAt': '" + ends + "',"
                + " 'reason': 'only a test'}";
    }

    private Answer create(String type, String rules, String prizes, Instant starts, Instant ends) throws Exception {
        Answer made = post(ADMIN, "/admin/lobby/contests", body(type, rules, prizes, starts, ends));
        if (made.getStatus() == 200) { // named by its id, for the news check
            long id = made.at("contestId").asLong();
            return change(id, "{'name': {'en': 'Weekend " + id + "', 'ko': '주말'}}");
        }
        return made;
    }

    /**
     * A published points event of guilds from this level; the clock moves past its start (the publish moves a start in the past to
     * the next whole minute 10 s ahead). @return its id
     */
    private long event(String rules, String prizes, Instant starts, Instant ends, int minGuildLevel) throws Exception {
        long id = create("POINTS", rules, prizes, starts, ends).at("contestId").asLong();
        if (minGuildLevel != 1) {
            assertThat(change(id, "{'minGuildLevel': " + minGuildLevel + "}").getStatus()).isEqualTo(200);
        }
        Answer published = publish(id);
        assertThat(published.getStatus()).as(published.getBody().toString()).isEqualTo(200);
        Instant start = Instant.parse(published.text("startsAt"));
        if (clock.instant().isBefore(start)) {
            clock.goForward(Duration.between(clock.instant(), start).plusSeconds(1));
        }
        return id;
    }

    private Instant startOf(long contestId) throws Exception {
        return Instant.parse(get(ADMIN, "/admin/lobby/contests/{id}", contestId).text("startsAt"));
    }

    /** "level exp" of the guild. */
    private String exp(long guildId) {
        return db.queryForObject("SELECT CONCAT(level, ' ', exp) FROM guild WHERE id = ?", String.class, guildId);
    }

    private Answer change(long contestId, String body) throws Exception {
        return put(ADMIN, "/admin/lobby/contests/" + contestId, "{'reason': 'only a test', " + body.substring(1).trim());
    }

    private Answer publish(long contestId) throws Exception {
        return post(ADMIN, "/admin/lobby/contests/{id}/publish", "{'reason': 'only a test'}", contestId);
    }

    private Answer cancel(long contestId) throws Exception {
        return post(ADMIN, "/admin/lobby/contests/{id}/cancel", "{'reason': 'only a test'}", contestId);
    }

    private void entry(long contestId, long guildId, long points) {
        db.update("INSERT INTO contest_entry (contest_id, guild_id, status, points, registered_at) VALUES (?, ?, 'ACTIVE', ?, ?)",
                contestId, guildId, points, utc(clock.instant()));
    }

    /** ResultRecorded of ranking: a life in this mode with the ticket of this guild. */
    private static String life(long account, String mode, int kills, long score, long guildId, Instant endedAt) {
        return event(account, "'mode': '" + mode + "', 'endedAt': '" + endedAt + "', 'score': " + score + ", 'kills': " + kills
                + ", 'endReason': 'KILLED', 'guildId': " + guildId);
    }

    /** The final life of a Domination match. */
    private static String finalLife(long account, int kills, boolean qualified, Boolean won, long guildId, Instant endedAt) {
        return event(account, "'mode': 'DOMINATION', 'endedAt': '" + endedAt + "', 'score': 900, 'kills': " + kills
                + ", 'endReason': 'MATCH_END', 'guildId': " + guildId + ", 'qualified': " + qualified + ", 'won': " + won);
    }

    /** A life in a challenge between guilds (friendly). */
    private static String friendly(long account, int kills, long guildId, Instant endedAt) {
        return event(account, "'mode': 'TEAMS2', 'endedAt': '" + endedAt + "', 'score': 900, 'kills': " + kills
                + ", 'endReason': 'KILLED', 'guildId': " + guildId + ", 'friendly': true");
    }

    private static String event(long account, String payload) {
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': 'ResultRecorded', 'aggregateId': " + account
                + ", 'occurredAt': '2026-12-22T12:00:00Z', 'payload': {" + payload + ", 'earned': 800, 'activeSeconds': 120,"
                + " 'botKills': 0, 'shapes': 9, 'gems': 1, 'maxLevel': 20}}";
    }

    /** "account guild points" */
    private List<String> scores(long contestId) {
        return db.queryForList("SELECT CONCAT(account_id, ' ', guild_id, ' ', points) FROM contest_member_score WHERE contest_id = ?"
                + " ORDER BY guild_id, points DESC", String.class, contestId);
    }

    /** "guild points", the most first */
    private List<String> entries(long contestId) {
        return db.queryForList("SELECT CONCAT(guild_id, ' ', points) FROM contest_entry WHERE contest_id = ? ORDER BY points DESC",
                String.class, contestId);
    }

    /** "guild place", or "guild out" */
    private List<String> places(long contestId) {
        return db.queryForList("SELECT CONCAT(guild_id, ' ', IF(status = 'OUT', 'out', final_place)) FROM contest_entry"
                + " WHERE contest_id = ? ORDER BY final_place IS NOT NULL, final_place", String.class, contestId);
    }

    private List<Long> boxes(long contestId) {
        return db.queryForList("SELECT aggregate_id FROM outbox WHERE type = 'ContestRewardIssued' AND destination = 'player'"
                + " AND JSON_EXTRACT(payload, '$.contestId') = ?", Long.class, contestId);
    }

    /** The en and ko titles, the en body and expireAt of the news post with this key; empty without one. */
    private List<String> news(String key) {
        List<String> found = db.queryForList("SELECT CONCAT_WS('|', JSON_UNQUOTE(JSON_EXTRACT(payload, '$.title.en')),"
                + " JSON_UNQUOTE(JSON_EXTRACT(payload, '$.title.ko')), JSON_UNQUOTE(JSON_EXTRACT(payload, '$.body.en')),"
                + " JSON_UNQUOTE(JSON_EXTRACT(payload, '$.expireAt'))) FROM outbox WHERE type = 'SystemNewsRequested'"
                + " AND JSON_UNQUOTE(JSON_EXTRACT(payload, '$.sourceKey')) = ?", String.class, key);
        return found.isEmpty() ? found : Arrays.asList(found.get(0).split("\\|", -1));
    }

    private String status(long contestId) {
        return db.queryForObject("SELECT status FROM contest WHERE id = ?", String.class, contestId);
    }

    private long treasury(long guildId) {
        return db.queryForObject("SELECT treasury_blue FROM guild WHERE id = ?", Long.class, guildId);
    }

    private String audit(String action, long contestId) {
        return db.queryForObject("SELECT CONCAT(reason, ' ', details) FROM admin_audit WHERE action = ? AND target_type = 'CONTEST'"
                + " AND target_id = ? ORDER BY id DESC LIMIT 1", String.class, action, String.valueOf(contestId));
    }

    private static List<Long> ids(com.fasterxml.jackson.databind.JsonNode cards) {
        List<Long> ids = new ArrayList<>();
        cards.forEach(c -> ids.add(c.get("contestId").asLong()));
        return ids;
    }

    private static String utc(Instant moment) {
        return moment.toString().replace('T', ' ').replace("Z", "");
    }
}
