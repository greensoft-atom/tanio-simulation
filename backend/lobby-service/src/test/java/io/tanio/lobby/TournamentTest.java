package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.lobby.contest.application.ContestEngine;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Tournaments up to the bracket (guild-battles.md §5.3, D186, step 5f part 1): the admin's draft, its checks and its publish with
 * the news post of the registration; the roster of a leader or a vice, its checks, the order of registration and the waiting list;
 * the withdrawal; the check-in and the lock-out from challenges (the squad queue checks the same mark); the seating 5 minutes before
 * the start with the seeds and the bracket, or the cancel with fewer than 4 guilds; the admin's cancel. Every test ends its
 * tournaments (CANCELLED), so the engine runs of the other tests find nothing of them.
 */
class TournamentTest extends ApiTest {

    private static final AtomicInteger NEXT_TAG = new AtomicInteger(700);
    private static final String RULES = "{'playersPerSide': 5}";

    @Autowired
    ContestEngine engine;

    @AfterEach
    void contestsOff() throws Exception {
        setting("contest.enabled", 0);
    }

    @Test
    void anAdminMakesATournamentChangesItAndOpensItsRegistration() throws Exception {
        Instant now = clock.instant();
        Instant starts = now.plus(Duration.ofHours(3)).truncatedTo(ChronoUnit.MINUTES);
        Instant opens = now.plus(Duration.ofMinutes(10));
        Instant closes = starts.minus(Duration.ofHours(1));
        assertThat(create(body(RULES, 8, opens, closes, starts).replace("'maxGuilds': 8, ", "")).at("error.message").asText())
                .contains("A tournament needs");
        assertThat(create(body(RULES, 8, opens, closes, starts).replace("'reason'", "'endsAt': '" + starts.plus(Duration.ofHours(2))
                + "', 'reason'")).at("error.message").asText()).contains("endsAt: a tournament's end follows");
        assertThat(create(body(RULES, 12, opens, closes, starts)).at("error.message").asText()).contains("maxGuilds: [8, 16, 32]");
        assertThat(create(body(RULES, 8, opens, starts.minus(Duration.ofMinutes(29)), starts)).at("error.message").asText())
                .contains("at least 30 min before startsAt");
        assertThat(create(body(RULES, 8, closes, opens, starts)).at("error.message").asText()).contains("comes after");
        assertThat(create(body(RULES, 8, now.minus(Duration.ofHours(2)), now.minus(Duration.ofHours(1)), starts)).at("error.message")
                .asText()).contains("The registration is over");
        assertThat(create(body(RULES, 8, opens, closes, now.plus(Duration.ofDays(61)))).at("error.message").asText())
                .contains("at most 60 days ahead");
        assertThat(create(body("{'playersPerSide': 7}", 8, opens, closes, starts)).at("error.message").asText())
                .contains("rules.playersPerSide: 5 or 10");
        assertThat(create(body("{'playersPerSide': 5, 'ruleSet': 'TAG'}", 8, opens, closes, starts)).at("error.message").asText())
                .contains("rules.ruleSet: KILLS or DOMINATION");
        assertThat(create(body("{'playersPerSide': 5, 'modes': ['TAG']}", 8, opens, closes, starts)).at("error.message").asText())
                .contains("'modes' isn't known");
        assertThat(create(body(RULES, 8, opens, closes, starts).replace("'reason'", "'prizes': {'places': [1], 'tiers': {'GOLD': 5}},"
                + " 'reason'")).at("error.message").asText()).contains("only in a season");
        Answer points = post(ADMIN, "/admin/lobby/contests", "{'type': 'POINTS', 'name': {'en': 'Weekend'}, 'rules': {'modes':"
                + " ['TAG'], 'perKill': 5}, 'maxGuilds': 8, 'startsAt': '" + starts + "', 'endsAt': '" + starts.plus(Duration.ofDays(1))
                + "', 'reason': 'only a test'}");
        assertThat(points.at("error.message").asText()).contains("maxGuilds and the registration are for tournaments");

        Answer made = create(body(RULES, 8, opens, closes, starts));
        assertThat(made.getStatus()).as(made.getBody().toString()).isEqualTo(200);
        long id = made.at("contestId").asLong();
        assertThat(made.text("status")).isEqualTo("DRAFT");
        assertThat(made.at("rules")).as("in its normal form").isEqualTo(new ObjectMapper().readTree(
                "{\"playersPerSide\":5,\"ruleSet\":\"KILLS\",\"statPolicy\":\"EQUAL\"}"));
        assertThat(made.text("statPolicy")).isEqualTo("EQUAL");
        assertThat(made.at("maxGuilds").asInt()).isEqualTo(8);
        assertThat(Instant.parse(made.text("endsAt"))).as("3 rounds: the final at +40 min, its 3 games")
                .isEqualTo(starts.plus(Duration.ofMinutes(100)));
        assertThat(made.at("prizes.places").toString()).as("the default prizes")
                .isEqualTo("[10000,6000,3000,3000,1500,1500,1500,1500]");
        assertThat(audit("CONTEST_CREATE", id)).contains("\"type\": \"TOURNAMENT\"", "\"maxGuilds\": 8");
        Team[] teams = {team(), team(), team()};
        assertThat(register(teams[0], id, teams[0].members).errorCode()).as("a draft is hidden").isEqualTo("CONTEST_NOT_FOUND");

        Answer changed = change(id, "{'maxGuilds': 16, 'rules': {'playersPerSide': 10, 'ruleSet': 'DOMINATION', 'statPolicy':"
                + " 'NORMAL'}}");
        assertThat(changed.getStatus()).as(changed.getBody().toString()).isEqualTo(200);
        assertThat(changed.text("statPolicy")).isEqualTo("NORMAL");
        assertThat(Instant.parse(changed.text("endsAt"))).as("4 rounds").isEqualTo(starts.plus(Duration.ofMinutes(120)));
        assertThat(change(id, "{'endsAt': '" + starts.plus(Duration.ofHours(5)) + "'}").at("error.message").asText())
                .contains("endsAt: a tournament's end follows");
        assertThat(change(id, "{'startsAt': '" + closes.plus(Duration.ofMinutes(20)) + "'}").at("error.message").asText())
                .contains("at least 30 min before startsAt");
        assertThat(change(id, "{'rules': " + RULES + "}").getStatus()).isEqualTo(200);
        assertThat(audit("CONTEST_UPDATE", id)).contains("\"maxGuilds\": 16");

        assertThat(publish(id).errorCode()).as("contests are off").isEqualTo("CONTEST_OFF");
        setting("contest.enabled", 1);
        Answer published = publish(id);
        assertThat(published.getStatus()).as(published.getBody().toString()).isEqualTo(200);
        assertThat(published.text("status")).isEqualTo("REGISTRATION");
        assertThat(published.at("publishedAt").isNull()).isFalse();
        assertThat(change(id, "{'maxGuilds': 8}").errorCode()).isEqualTo("CONTEST_NOT_DRAFT");
        assertThat(news("contest-" + id + "-open")).as("en title, en body, expireAt").containsExactly("Cup " + id, "A tournament of 16"
                + " guilds, 5 a side, Kills, equal stats. Leaders and vices register a roster of 5 to 8 members (in the guild for 24 h)"
                + " from " + utc(opens) + " to " + utc(closes) + " UTC, and check in 20 to 5 minutes before the start at " + utc(starts)
                + " UTC.", starts.toString());

        long player = teams[0].members.get(1);
        Answer seen = get(player, "/social/contests/{id}", id);
        assertThat(seen.getStatus()).as(seen.getBody().toString()).isEqualTo(200);
        assertThat(seen.text("contest.status")).isEqualTo("REGISTRATION");
        assertThat(seen.at("entries")).isEmpty();
        assertThat(seen.at("myEntry").isNull()).isTrue();
        assertThat(seen.at("bracket")).isEmpty();
        assertThat(seen.at("myPoints").isNull()).isTrue();
        assertThat(ids(get(player, "/social/contests").at("coming"))).contains(id);
        assertThat(register(teams[0], id, teams[0].members).at("error.message").asText()).as("it opens in 10 min")
                .contains("Registration is from");

        clock.goForward(Duration.ofMinutes(11));
        db.update("UPDATE contest SET max_guilds = 1 WHERE id = ?", id); // one place: three guilds fill it and its waiting list
        assertThat(register(teams[0], id, teams[0].members).text("status")).isEqualTo("REGISTERED");
        Answer second = register(teams[1], id, teams[1].members);
        assertThat(second.at("position").asInt()).isEqualTo(2);
        assertThat(second.at("waiting").asBoolean()).isTrue();
        assertThat(register(teams[2], id, teams[2].members).errorCode()).isEqualTo("CONTEST_FULL");
        assertThat(register(teams[1], id, teams[1].members).getStatus()).as("a change is no new entry").isEqualTo(200);

        assertThat(cancel(id).getStatus()).isEqualTo(200);
        assertThat(news("contest-" + id + "-cancel")).hasSize(3);
        assertThat(register(teams[0], id, teams[0].members).errorCode()).isEqualTo("CONTEST_REGISTRATION_CLOSED");
    }

    @Test
    void guildsRegisterCheckInAndTakeThePlacesOfTheBracketByTheirOrderAndRating() throws Exception {
        List<Team> t = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            t.add(team());
        }
        setting("contest.enabled", 1);
        Instant now = clock.instant();
        Instant starts = now.plus(Duration.ofHours(1)).truncatedTo(ChronoUnit.MINUTES);
        long id = tournament(now, starts);
        db.update("UPDATE contest SET max_guilds = 4 WHERE id = ?", id); // four places: the 5th and 6th guild wait

        Team first = t.get(0);
        assertThat(put(first.members.get(1), entryPath(id), roster(first.members)).errorCode()).isEqualTo("GUILD_NOT_ALLOWED");
        assertThat(put(player(), entryPath(id), roster(first.members)).errorCode()).isEqualTo("GUILD_NONE");
        assertThat(register(first, id, first.members.subList(0, 4)).at("error.message").asText()).contains("5 to 8 players");
        List<Long> twice = new ArrayList<>(first.members);
        twice.add(first.members.get(0));
        assertThat(register(first, id, twice).at("error.message").asText()).contains("each player once");
        List<Long> stranger = new ArrayList<>(first.members);
        stranger.add(t.get(1).members.get(1));
        assertThat(register(first, id, stranger).at("error.message").asText()).contains("isn't a member of your guild");
        long newcomer = join(first, false);
        List<Long> withNewcomer = new ArrayList<>(first.members);
        withNewcomer.add(newcomer);
        assertThat(register(first, id, withNewcomer).at("error.message").asText()).contains("for less than 24 h");
        db.update("UPDATE contest SET min_guild_level = 3 WHERE id = ?", id);
        assertThat(register(first, id, first.members).errorCode()).isEqualTo("CONTEST_GUILD_LEVEL");
        db.update("UPDATE contest SET min_guild_level = 1 WHERE id = ?", id);
        db.update("INSERT INTO contest_roster (contest_id, account_id, guild_id) VALUES (?, ?, ?)", id, t.get(1).members.get(4),
                first.guildId); // as if the player was on this roster before they moved to the second guild
        assertThat(register(t.get(1), id, t.get(1).members).errorCode()).isEqualTo("CONTEST_ROSTER_TAKEN");
        db.update("DELETE FROM contest_roster WHERE contest_id = ?", id);
        assertThat(count("contest_entry WHERE contest_id = ?", id)).as("no entry from refusals").isZero();

        Answer registered = register(first, id, first.members);
        assertThat(registered.getStatus()).as(registered.getBody().toString()).isEqualTo(200);
        assertThat(registered.text("status")).isEqualTo("REGISTERED");
        assertThat(registered.at("position").asInt()).isEqualTo(1);
        assertThat(registered.at("waiting").asBoolean()).isFalse();
        assertThat(registered.at("seed").isNull()).isTrue();
        assertThat(longs(registered.at("roster"))).containsExactlyElementsOf(first.members);
        Instant registeredAt = Instant.parse(registered.text("registeredAt"));
        Team third = t.get(2);
        long sixth = join(third, true);
        List<Long> withSubstitute = new ArrayList<>(third.members.subList(1, 5));
        withSubstitute.addAll(Arrays.asList(sixth, third.members.get(0))); // the leader is the substitute
        for (int i = 1; i < 6; i++) {
            Answer answer = register(t.get(i), id, i == 2 ? withSubstitute : t.get(i).members);
            assertThat(answer.at("position").asInt()).as(answer.getBody().toString()).isEqualTo(i + 1);
            assertThat(answer.at("waiting").asBoolean()).isEqualTo(i >= 4);
        }
        assertThat(roster(id, third)).as("the starters, then the substitute").containsExactly(third.members.get(1) + " 0",
                third.members.get(2) + " 0", third.members.get(3) + " 0", third.members.get(4) + " 0", sixth + " 0",
                third.members.get(0) + " 1");
        assertThat(longs(register(third, id, third.members).at("roster"))).as("the sixth is dropped, the leader a starter")
                .containsExactlyElementsOf(third.members);
        List<Long> sixthLast = new ArrayList<>(third.members);
        sixthLast.add(sixth);
        assertThat(register(third, id, sixthLast).at("position").asInt()).isEqualTo(3);
        assertThat(roster(id, third)).containsExactly(third.members.get(0) + " 0", third.members.get(1) + " 0",
                third.members.get(2) + " 0", third.members.get(3) + " 0", third.members.get(4) + " 0", sixth + " 1");
        List<Long> reversed = new ArrayList<>(first.members);
        Collections.reverse(reversed);
        Answer again = register(first, id, reversed);
        assertThat(again.at("position").asInt()).as("a change keeps the order").isEqualTo(1);
        assertThat(Instant.parse(again.text("registeredAt"))).isEqualTo(registeredAt);

        Team fourth = t.get(3);
        assertThat(delete(fourth.members.get(0), entryPath(id)).getStatus()).isEqualTo(204);
        assertThat(delete(fourth.members.get(0), entryPath(id)).errorCode()).isEqualTo("CONTEST_NOT_ENTERED");
        assertThat(register(fourth, id, fourth.members).at("position").asInt()).as("registered again: last").isEqualTo(6);
        Answer seen = get(t.get(4).members.get(2), "/social/contests/{id}", id);
        assertThat(seen.getStatus()).as(seen.getBody().toString()).isEqualTo(200);
        assertThat(guildIds(seen.at("entries"))).containsExactly(t.get(0).guildId, t.get(1).guildId, t.get(2).guildId,
                t.get(4).guildId, t.get(5).guildId, t.get(3).guildId);
        assertThat(seen.at("entries.0.roster").isNull()).as("only for the guild's own players").isTrue();
        assertThat(seen.at("entries.3.waiting").asBoolean()).as("a place, by the withdrawal").isFalse();
        assertThat(seen.at("myEntry.position").asInt()).isEqualTo(4);
        assertThat(longs(seen.at("myEntry.roster"))).hasSize(5);
        assertThat(checkIn(first, id).errorCode()).as("too early").isEqualTo("CONTEST_CHECK_IN_CLOSED");
        Answer atATime = post(first.members.get(0), "/social/guild/challenges", "{'guildId': " + t.get(4).guildId
                + ", 'playersPerSide': 5, 'startsAt': '" + starts.plus(Duration.ofHours(3)) + "'}");
        assertThat(atATime.getStatus()).as(atATime.getBody().toString()).isEqualTo(200);

        clock.goForward(Duration.between(clock.instant(), starts.minus(Duration.ofMinutes(15))));
        assertThat(register(first, id, first.members).errorCode()).isEqualTo("CONTEST_REGISTRATION_CLOSED");
        for (int i : new int[] {0, 1, 2, 2, 5, 3}) { // the fifth guild doesn't come; the third twice
            Answer checked = checkIn(t.get(i), id);
            assertThat(checked.getStatus()).as(checked.getBody().toString()).isEqualTo(200);
            assertThat(checked.text("status")).isEqualTo("CHECKED_IN");
        }
        assertThat(tournamentOf(first)).isEqualTo(id);
        Answer challenge = post(first.members.get(0), "/social/guild/challenges", "{'guildId': " + t.get(4).guildId
                + ", 'playersPerSide': 5}");
        assertThat(challenge.errorCode()).isEqualTo("GUILD_IN_TOURNAMENT");
        assertThat(post(t.get(4).members.get(0), "/social/guild/challenges", "{'guildId': " + first.guildId + ", 'playersPerSide': 5}")
                .errorCode()).as("nor be challenged").isEqualTo("GUILD_IN_TOURNAMENT");
        assertThat(post(t.get(4).members.get(0), "/social/guild/challenges/{id}/agree", null, atATime.at("challengeId").asLong())
                .errorCode()).as("nor get a yes").isEqualTo("GUILD_IN_TOURNAMENT");
        ratings(t.get(5), 1300); // the seeds: the sixth guild, the second and third (equal: the order of registration), the first
        ratings(t.get(1), 1200);
        ratings(t.get(2), 1200);

        clock.goForward(Duration.between(clock.instant(), starts.minus(Duration.ofMinutes(5))));
        assertThat(engine.run()).contains("seated 1");
        assertThat(status(id)).isEqualTo("RUNNING");
        Answer entries = get(ADMIN, "/admin/lobby/contests/{id}/entries", id);
        assertThat(entries.getStatus()).as(entries.getBody().toString()).isEqualTo(200);
        List<String> rows = StreamSupport.stream(entries.getBody().spliterator(), false).map(e -> e.at("/guild/guildId").asLong() + " "
                + e.at("/status").asText() + " " + e.at("/seed").asText() + " " + e.at("/roster").size()).collect(Collectors.toList());
        assertThat(rows).containsExactly(t.get(0).guildId + " ACTIVE 4 5", t.get(1).guildId + " ACTIVE 2 5",
                t.get(2).guildId + " ACTIVE 3 6", t.get(4).guildId + " OUT null 5", t.get(5).guildId + " ACTIVE 1 5",
                t.get(3).guildId + " OUT null 5");
        Answer bracket = get(ADMIN, "/admin/lobby/contests/{id}/bracket", id);
        assertThat(slots(bracket.getBody())).containsExactly(
                "1.0 " + t.get(5).guildId + " v " + t.get(0).guildId + " WAITING " + starts,
                "1.1 " + t.get(1).guildId + " v " + t.get(2).guildId + " WAITING " + starts,
                "2.0 null v null WAITING " + starts.plus(Duration.ofMinutes(20)));
        Answer contest = get(ADMIN, "/admin/lobby/contests/{id}", id);
        assertThat(Instant.parse(contest.text("endsAt"))).as("a bracket of 4: 2 rounds").isEqualTo(starts.plus(Duration.ofMinutes(80)));
        assertThat(slots(get(first.members.get(3), "/social/contests/{id}", id).at("bracket"))).hasSize(3);
        assertThat(tournamentOf(t.get(3))).as("out: free again").isNull();
        assertThat(tournamentOf(t.get(4))).isNull();
        assertThat(tournamentOf(t.get(5))).isEqualTo(id);
        assertThat(engine.run()).doesNotContain("seated");
        assertThat(checkIn(first, id).errorCode()).isEqualTo("CONTEST_CHECK_IN_CLOSED");
        assertThat(delete(first.members.get(0), entryPath(id)).errorCode()).isEqualTo("CONTEST_REGISTRATION_CLOSED");

        assertThat(cancel(id).getStatus()).isEqualTo(200);
        assertThat(tournamentOf(first)).as("the cancel frees them all").isNull();
        assertThat(tournamentOf(t.get(5))).isNull();
    }

    @Test
    void withFewerThanFourGuildsCheckedInTheTournamentIsCancelled() throws Exception {
        List<Team> t = Arrays.asList(team(), team(), team(), team(), team());
        setting("contest.enabled", 1);
        Instant now = clock.instant();
        Instant starts = now.plus(Duration.ofHours(1)).truncatedTo(ChronoUnit.MINUTES);
        long id = tournament(now, starts);
        long other = tournament(now, starts); // at the same time
        for (Team team : t) {
            assertThat(register(team, id, team.members).getStatus()).isEqualTo(200);
        }
        assertThat(register(t.get(0), other, t.get(0).members).getStatus()).as("a roster per tournament").isEqualTo(200);
        assertThat(register(t.get(3), other, t.get(3).members).getStatus()).isEqualTo(200);

        clock.goForward(Duration.between(clock.instant(), starts.minus(Duration.ofMinutes(10))));
        for (Team team : Arrays.asList(t.get(0), t.get(1), t.get(2), t.get(4))) {
            assertThat(checkIn(team, id).getStatus()).isEqualTo(200);
        }
        assertThat(checkIn(t.get(0), other).errorCode()).as("it plays in the first").isEqualTo("GUILD_IN_TOURNAMENT");
        assertThat(checkIn(t.get(3), other).getStatus()).isEqualTo(200);
        assertThat(tournamentOf(t.get(3))).isEqualTo(other);
        assertThat(delete(t.get(4).members.get(0), entryPath(id)).getStatus()).as("a withdrawal after the check-in").isEqualTo(204);
        assertThat(tournamentOf(t.get(4))).isNull();
        assertThat(cancel(other).getStatus()).isEqualTo(200);
        assertThat(tournamentOf(t.get(3))).as("the admin's cancel frees it").isNull();
        assertThat(db.queryForList("SELECT status FROM contest_entry WHERE contest_id = ?", String.class, other)).hasSize(2)
                .containsOnly("OUT");

        clock.goForward(Duration.between(clock.instant(), starts.minus(Duration.ofMinutes(5))));
        assertThat(delete(t.get(1).members.get(0), entryPath(id)).errorCode()).as("from 5 min before the start")
                .isEqualTo("CONTEST_REGISTRATION_CLOSED");
        assertThat(engine.run()).contains("seated 1");
        assertThat(status(id)).isEqualTo("CANCELLED");
        assertThat(db.queryForList("SELECT status FROM contest_entry WHERE contest_id = ?", String.class, id)).hasSize(4)
                .containsOnly("OUT");
        assertThat(tournamentOf(t.get(0))).isNull();
        assertThat(count("contest_bracket WHERE contest_id = ?", id)).isZero();
        assertThat(news("contest-" + id + "-cancel")).containsExactly("Cup " + id + ": cancelled", "Only 3 guilds checked in, fewer than"
                + " 4: the tournament is cancelled. It gives no prizes.", news("contest-" + id + "-cancel").get(2));
        assertThat(db.queryForObject("SELECT JSON_UNQUOTE(JSON_EXTRACT(payload, '$.ends[0]')) FROM outbox WHERE type ="
                + " 'SystemNewsRequested' AND JSON_UNQUOTE(JSON_EXTRACT(payload, '$.sourceKey')) = ?", String.class, "contest-" + id
                + "-cancel")).isEqualTo("contest-" + id + "-open");
    }

    private static final class Team {
        final long guildId;
        final List<Long> members;

        Team(long guildId, List<Long> members) {
            this.guildId = guildId;
            this.members = members;
        }
    }

    /** A new guild with its leader (the first) and four members, all members for 25 hours. */
    private Team team() throws Exception {
        long leader = player();
        db.update("UPDATE player_card SET level = 10 WHERE account_id = ?", leader);
        String tag = "T" + NEXT_TAG.incrementAndGet();
        Answer created = post(leader, "/social/guilds", "{'name': 'Guild " + tag + "', 'tag': '" + tag + "', 'joinPolicy': 'OPEN'}");
        assertThat(created.getStatus()).as(created.getBody().toString()).isEqualTo(200);
        long guildId = created.at("guild.guildId").asLong();
        List<Long> members = new ArrayList<>(Collections.singletonList(leader));
        for (int i = 0; i < 4; i++) {
            members.add(join(guildId));
        }
        db.update("UPDATE guild_member SET joined_at = joined_at - INTERVAL 25 HOUR WHERE guild_id = ?", guildId);
        return new Team(guildId, members);
    }

    /** A new member, for 25 hours if long. */
    private long join(Team team, boolean longAgo) throws Exception {
        long account = join(team.guildId);
        if (longAgo) {
            db.update("UPDATE guild_member SET joined_at = joined_at - INTERVAL 25 HOUR WHERE account_id = ?", account);
        }
        return account;
    }

    private long join(long guildId) throws Exception {
        long account = player();
        Answer joined = post(account, "/social/guilds/{id}/join-requests", null, guildId);
        assertThat(joined.at("joined").asBoolean()).as(joined.getBody().toString()).isTrue();
        return account;
    }

    /** A published tournament of 8, 5 a side: registration from now until 30 min before the start. */
    private long tournament(Instant now, Instant starts) throws Exception {
        Answer made = create(body(RULES, 8, now, starts.minus(Duration.ofMinutes(30)), starts));
        assertThat(made.getStatus()).as(made.getBody().toString()).isEqualTo(200);
        long id = made.at("contestId").asLong();
        assertThat(publish(id).getStatus()).isEqualTo(200);
        return id;
    }

    private String body(String rules, int maxGuilds, Instant opens, Instant closes, Instant starts) {
        return "{'type': 'TOURNAMENT', 'name': {'en': 'Cup', 'ko': '컵'}, 'rules': " + rules + ", 'maxGuilds': " + maxGuilds
                + ", 'registrationOpensAt': '" + opens + "', 'registrationClosesAt': '" + closes + "', 'startsAt': '" + starts + "',"
                + " 'reason': 'only a test'}";
    }

    /** Made with its id in the English name, so that its news post is easy to tell. */
    private Answer create(String body) throws Exception {
        Answer made = post(ADMIN, "/admin/lobby/contests", body);
        if (made.getStatus() == 200) {
            long id = made.at("contestId").asLong();
            return change(id, "{'name': {'en': 'Cup " + id + "', 'ko': '컵'}}");
        }
        return made;
    }

    private Answer change(long contestId, String body) throws Exception {
        return put(ADMIN, "/admin/lobby/contests/" + contestId, body.replaceFirst("}$", ", 'reason': 'only a test'}"));
    }

    private Answer publish(long contestId) throws Exception {
        return post(ADMIN, "/admin/lobby/contests/{id}/publish", "{'reason': 'only a test'}", contestId);
    }

    private Answer cancel(long contestId) throws Exception {
        return post(ADMIN, "/admin/lobby/contests/{id}/cancel", "{'reason': 'only a test'}", contestId);
    }

    private Answer register(Team team, long contestId, List<Long> accountIds) throws Exception {
        return put(team.members.get(0), entryPath(contestId), roster(accountIds));
    }

    private Answer checkIn(Team team, long contestId) throws Exception {
        return post(team.members.get(0), entryPath(contestId).replace("/entry", "/check-in"), null);
    }

    private static String entryPath(long contestId) {
        return "/social/guild/contests/" + contestId + "/entry";
    }

    private static String roster(List<Long> accountIds) {
        return "{'accountIds': " + accountIds + "}";
    }

    /** The roster rows of a guild: "account substitute", the starters first. */
    private List<String> roster(long contestId, Team team) {
        return db.queryForList("SELECT CONCAT(account_id, ' ', substitute) FROM contest_roster WHERE contest_id = ? AND guild_id = ?"
                + " ORDER BY substitute, account_id", String.class, contestId, team.guildId);
    }

    private void ratings(Team team, int rating) {
        db.update("INSERT INTO guild_stats (guild_id, rating, rating_season) VALUES (?, ?, 1000)", team.guildId, rating);
    }

    private Long tournamentOf(Team team) {
        return db.queryForObject("SELECT tournament_id FROM guild WHERE id = ?", Long.class, team.guildId);
    }

    private String status(long contestId) {
        return db.queryForObject("SELECT status FROM contest WHERE id = ?", String.class, contestId);
    }

    private List<String> news(String key) {
        List<String> found = db.queryForList("SELECT CONCAT_WS('|', JSON_UNQUOTE(JSON_EXTRACT(payload, '$.title.en')),"
                + " JSON_UNQUOTE(JSON_EXTRACT(payload, '$.body.en')), JSON_UNQUOTE(JSON_EXTRACT(payload, '$.expireAt'))) FROM outbox"
                + " WHERE type = 'SystemNewsRequested' AND JSON_UNQUOTE(JSON_EXTRACT(payload, '$.sourceKey')) = ?", String.class, key);
        return found.isEmpty() ? found : Arrays.asList(found.get(0).split("\\|", -1));
    }

    private String audit(String action, long contestId) {
        return db.queryForObject("SELECT CONCAT(reason, ' ', details) FROM admin_audit WHERE action = ? AND target_type = 'CONTEST'"
                + " AND target_id = ? ORDER BY id DESC LIMIT 1", String.class, action, String.valueOf(contestId));
    }

    private static List<String> slots(JsonNode slots) {
        return StreamSupport.stream(slots.spliterator(), false).map(s -> s.at("/round").asInt() + "." + s.at("/slot").asInt() + " "
                + (s.at("/guildA").isNull() ? "null" : s.at("/guildA/guildId").asText()) + " v "
                + (s.at("/guildB").isNull() ? "null" : s.at("/guildB/guildId").asText()) + " " + s.at("/status").asText() + " "
                + Instant.parse(s.at("/startsAt").asText())).collect(Collectors.toList());
    }

    private static List<Long> guildIds(JsonNode entries) {
        return StreamSupport.stream(entries.spliterator(), false).map(e -> e.at("/guild/guildId").asLong()).collect(Collectors.toList());
    }

    private static List<Long> longs(JsonNode values) {
        return StreamSupport.stream(values.spliterator(), false).map(JsonNode::asLong).collect(Collectors.toList());
    }

    private static List<Long> ids(JsonNode cards) {
        return StreamSupport.stream(cards.spliterator(), false).map(c -> c.at("/contestId").asLong()).collect(Collectors.toList());
    }

    private static String utc(Instant moment) {
        return moment.toString().substring(0, 16).replace('T', ' ');
    }
}
