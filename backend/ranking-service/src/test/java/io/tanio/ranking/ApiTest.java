package io.tanio.ranking;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import io.tanio.common.data.Settings;
import io.tanio.game.result.LifeResult;
import io.tanio.test.Answer;
import io.tanio.test.ServiceTest;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Base of the tests of this service: requests as any player or as an admin, results as a game-server sends them, events as
 * player-service sends them. Every test starts with empty tables.
 */
abstract class ApiTest extends ServiceTest {

    static final long ADMIN = 999_999;
    private static final AtomicLong NEXT_ACCOUNT = new AtomicLong(1000);

    @Autowired
    Settings settings;

    @BeforeEach
    void emptyTables() {
        for (String table : new String[] {"life_result", "match_result", "player_stats", "leaderboard_entry", "player_card", "guild_card",
                "outbox", "processed_event"}) {
            db.update("DELETE FROM " + table);
        }
        db.update("UPDATE setting SET value = '\"2026-12-21\"' WHERE name = 'season.first-day'");
        settings.readAgain();
        clock.goForward(Duration.ofSeconds(31)); // the tops that an earlier test cached are old now
    }

    long newAccount() {
        return NEXT_ACCOUNT.incrementAndGet();
    }

    /** A life as the game-server sends it: 5 minutes from start to end, 4 of them active. */
    static LifeResult.LifeResultBuilder life(long account, Instant endedAt) {
        return LifeResult.builder().lifeId(UUID.randomUUID()).accountId(account).mode("FFA").node(1).roomId("1-1")
                .startedAt(endedAt.minusSeconds(300)).endedAt(endedAt).score(1000L).earned(900L).maxLevel(20).kills(2).botKills(1)
                .shapes(40).gems(3).activeSeconds(240).endReason("KILLED");
    }

    Instant minutesAgo(int minutes) {
        return clock.instant().minusSeconds(60L * minutes);
    }

    Answer results(LifeResult... lives) throws Exception {
        return send(MockMvcRequestBuilders.post("/internal/results").header("X-Internal-Token", "test-token"),
                json.writeValueAsString(Arrays.asList(lives)));
    }

    /** Stores the lives and fails if one isn't stored. */
    void played(LifeResult... lives) throws Exception {
        Answer answer = results(lives);
        if (answer.getStatus() != 200 || answer.at("stored").asInt() != lives.length) {
            throw new IllegalStateException(answer.getBody().toString());
        }
    }

    Answer events(String... events) throws Exception {
        return send(MockMvcRequestBuilders.post("/internal/events").header("X-Internal-Token", "test-token"),
                "{'events': [" + String.join(",", events) + "]}");
    }

    /** ProfileChanged as player-service sends it. */
    static String card(long account, String nickname, int level, String status, long version, Instant at) {
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': 'ProfileChanged', 'aggregateId': " + account + ", 'occurredAt': '" + at
                + "', 'payload': {'nickname': '" + nickname + "', 'tag': 1234, 'avatar': '', 'level': " + level + ", 'vipLevel': 0,"
                + " 'status': '" + status + "', 'profileVersion': " + version + "}}";
    }

    /** ProfileChanged of a player in a guild (from step 4f). */
    static String cardInGuild(long account, long guildId, long version) {
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': 'ProfileChanged', 'aggregateId': " + account + ", 'occurredAt':"
                + " '2026-12-21T12:00:00Z', 'payload': {'nickname': 'Hero" + account + "', 'tag': 1234, 'avatar': '', 'level': 10,"
                + " 'vipLevel': 0, 'status': 'ACTIVE', 'profileVersion': " + version + ", 'guildId': " + guildId + "}}";
    }

    /** GuildChanged as lobby sends it; tag null = disbanded. */
    static String guild(long guildId, String tag, long version) {
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': 'GuildChanged', 'aggregateId': " + guildId + ", 'occurredAt':"
                + " '2026-12-21T12:00:00Z', 'payload': {'name': 'The " + tag + "', 'tag': " + (tag == null ? "null" : "'" + tag + "'")
                + ", 'level': 2, 'version': " + version + "}}";
    }

    /** A visible card at level 10. */
    void cardOf(long... accounts) throws Exception {
        for (long account : accounts) {
            events(card(account, "Hero" + account, 10, "ACTIVE", 1, clock.instant()));
        }
    }

    Answer get(long account, String path, Object... values) throws Exception {
        return send(HttpMethod.GET, account, path, null, values);
    }

    Answer post(long account, String path, String body, Object... values) throws Exception {
        return send(HttpMethod.POST, account, path, body, values);
    }

    Answer put(long account, String path, String body, Object... values) throws Exception {
        return send(HttpMethod.PUT, account, path, body, values);
    }

    private Answer send(HttpMethod method, long account, String path, String body, Object... values) throws Exception {
        MockHttpServletRequestBuilder request = request(method, "/api/v1" + path, values).with(jwt().jwt(t -> t.subject(String.valueOf(account)))
                .authorities(new SimpleGrantedAuthority(account == ADMIN ? "ROLE_ADMIN" : "ROLE_PLAYER")));
        return send(request, body);
    }
}
