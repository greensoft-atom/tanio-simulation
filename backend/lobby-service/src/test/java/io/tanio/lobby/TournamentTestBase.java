package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.lobby.contest.application.ContestEngine;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * What the tournament tests share (guild-battles.md §5.3, D186): guilds of five, a published tournament, its rosters and check-ins,
 * and reads of its rows. Every test ends its tournaments, so the engine runs of the other tests find nothing of them.
 */
abstract class TournamentTestBase extends ApiTest {

    static final AtomicInteger NEXT_TAG = new AtomicInteger(700);
    static final String RULES = "{'playersPerSide': 5}";

    @Autowired
    ContestEngine engine;

    @AfterEach
    void contestsOff() throws Exception {
        setting("contest.enabled", 0);
    }

    static final class Team {
        final long guildId;
        final List<Long> members;

        Team(long guildId, List<Long> members) {
            this.guildId = guildId;
            this.members = members;
        }
    }

    /** A new guild with its leader (the first) and four members, all members for 25 hours. */
    Team team() throws Exception {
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
    long join(Team team, boolean longAgo) throws Exception {
        long account = join(team.guildId);
        if (longAgo) {
            db.update("UPDATE guild_member SET joined_at = joined_at - INTERVAL 25 HOUR WHERE account_id = ?", account);
        }
        return account;
    }

    long join(long guildId) throws Exception {
        long account = player();
        Answer joined = post(account, "/social/guilds/{id}/join-requests", null, guildId);
        assertThat(joined.at("joined").asBoolean()).as(joined.getBody().toString()).isTrue();
        return account;
    }

    /** A published tournament of 8, 5 a side: registration from now until 30 min before the start. */
    long tournament(Instant now, Instant starts) throws Exception {
        Answer made = create(body(RULES, 8, now, starts.minus(Duration.ofMinutes(30)), starts));
        assertThat(made.getStatus()).as(made.getBody().toString()).isEqualTo(200);
        long id = made.at("contestId").asLong();
        assertThat(publish(id).getStatus()).isEqualTo(200);
        return id;
    }

    String body(String rules, int maxGuilds, Instant opens, Instant closes, Instant starts) {
        return "{'type': 'TOURNAMENT', 'name': {'en': 'Cup', 'ko': '컵'}, 'rules': " + rules + ", 'maxGuilds': " + maxGuilds
                + ", 'registrationOpensAt': '" + opens + "', 'registrationClosesAt': '" + closes + "', 'startsAt': '" + starts + "',"
                + " 'reason': 'only a test'}";
    }

    /** Made with its id in the English name, so that its news post is easy to tell. */
    Answer create(String body) throws Exception {
        Answer made = post(ADMIN, "/admin/lobby/contests", body);
        if (made.getStatus() == 200) {
            long id = made.at("contestId").asLong();
            return change(id, "{'name': {'en': 'Cup " + id + "', 'ko': '컵'}}");
        }
        return made;
    }

    Answer change(long contestId, String body) throws Exception {
        return put(ADMIN, "/admin/lobby/contests/" + contestId, body.replaceFirst("}$", ", 'reason': 'only a test'}"));
    }

    Answer publish(long contestId) throws Exception {
        return post(ADMIN, "/admin/lobby/contests/{id}/publish", "{'reason': 'only a test'}", contestId);
    }

    Answer cancel(long contestId) throws Exception {
        return post(ADMIN, "/admin/lobby/contests/{id}/cancel", "{'reason': 'only a test'}", contestId);
    }

    Answer register(Team team, long contestId, List<Long> accountIds) throws Exception {
        return put(team.members.get(0), entryPath(contestId), roster(accountIds));
    }

    Answer checkIn(Team team, long contestId) throws Exception {
        return post(team.members.get(0), entryPath(contestId).replace("/entry", "/check-in"), null);
    }

    static String entryPath(long contestId) {
        return "/social/guild/contests/" + contestId + "/entry";
    }

    static String roster(List<Long> accountIds) {
        return "{'accountIds': " + accountIds + "}";
    }

    /** The roster rows of a guild: "account substitute", the starters first. */
    List<String> roster(long contestId, Team team) {
        return db.queryForList("SELECT CONCAT(account_id, ' ', substitute) FROM contest_roster WHERE contest_id = ? AND guild_id = ?"
                + " ORDER BY substitute, account_id", String.class, contestId, team.guildId);
    }

    void ratings(Team team, int rating) {
        db.update("INSERT INTO guild_stats (guild_id, rating, rating_season) VALUES (?, ?, 1000)", team.guildId, rating);
    }

    Long tournamentOf(Team team) {
        return db.queryForObject("SELECT tournament_id FROM guild WHERE id = ?", Long.class, team.guildId);
    }

    String status(long contestId) {
        return db.queryForObject("SELECT status FROM contest WHERE id = ?", String.class, contestId);
    }

    List<String> news(String key) {
        List<String> found = db.queryForList("SELECT CONCAT_WS('|', JSON_UNQUOTE(JSON_EXTRACT(payload, '$.title.en')),"
                + " JSON_UNQUOTE(JSON_EXTRACT(payload, '$.body.en')), JSON_UNQUOTE(JSON_EXTRACT(payload, '$.expireAt'))) FROM outbox"
                + " WHERE type = 'SystemNewsRequested' AND JSON_UNQUOTE(JSON_EXTRACT(payload, '$.sourceKey')) = ?", String.class, key);
        return found.isEmpty() ? found : Arrays.asList(found.get(0).split("\\|", -1));
    }

    String audit(String action, long contestId) {
        return db.queryForObject("SELECT CONCAT(reason, ' ', details) FROM admin_audit WHERE action = ? AND target_type = 'CONTEST'"
                + " AND target_id = ? ORDER BY id DESC LIMIT 1", String.class, action, String.valueOf(contestId));
    }

    static List<String> slots(JsonNode slots) {
        return StreamSupport.stream(slots.spliterator(), false).map(s -> s.at("/round").asInt() + "." + s.at("/slot").asInt() + " "
                + (s.at("/guildA").isNull() ? "null" : s.at("/guildA/guildId").asText()) + " v "
                + (s.at("/guildB").isNull() ? "null" : s.at("/guildB/guildId").asText()) + " " + s.at("/status").asText() + " "
                + Instant.parse(s.at("/startsAt").asText())).collect(Collectors.toList());
    }

    static List<Long> guildIds(JsonNode entries) {
        return StreamSupport.stream(entries.spliterator(), false).map(e -> e.at("/guild/guildId").asLong()).collect(Collectors.toList());
    }

    static List<Long> longs(JsonNode values) {
        return StreamSupport.stream(values.spliterator(), false).map(JsonNode::asLong).collect(Collectors.toList());
    }

    static List<Long> ids(JsonNode cards) {
        return StreamSupport.stream(cards.spliterator(), false).map(c -> c.at("/contestId").asLong()).collect(Collectors.toList());
    }

    static String utc(Instant moment) {
        return moment.toString().substring(0, 16).replace('T', ' ');
    }
}
