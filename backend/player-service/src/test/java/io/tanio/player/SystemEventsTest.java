package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.player.liveops.application.NewsService;
import io.tanio.test.Answer;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * The events of the guild contests into player-service (liveops.md §3, §4, D181): a news post of the system once per key, a contest
 * box once per player and contest; a post that can't be shown is refused, one that came after its end and a box that isn't a gift
 * change nothing.
 */
class SystemEventsTest extends ApiTest {

    private static final AtomicLong NEXT_CONTEST = new AtomicLong(System.currentTimeMillis());

    @Autowired
    NewsService news;

    @Test
    void aSystemPostIsPublishedOncePerKeyAndOneThatCantBeShownIsRefused() throws Exception {
        String key = "contest-" + UUID.randomUUID().toString().substring(0, 8);
        String post = systemNews(key, "EVENT", "{'en': 'Season S3 is over', 'ko': '시즌 S3 종료'}", "{'en': '1st: [ABC]'}", null);
        assertThat(events(post).getBody().get("refused")).isEmpty();
        assertThat(events(systemNews(key, "NOTICE", "{'en': 'Again'}", "{'en': 'Again'}", null)).getBody().get("refused"))
                .as("the same key: nothing new").isEmpty();
        assertThat(count("news WHERE source_key = ? AND author_type = 'SYSTEM' AND status = 'PUBLISHED' AND created_by IS NULL", key))
                .isEqualTo(1);

        JsonNode admin = get(ADMIN, "/admin/player/news").getBody();
        JsonNode item = admin.get("items").get(0);
        assertThat(item.get("authorType").asText()).isEqualTo("SYSTEM");
        assertThat(item.at("/title/en").asText()).isEqualTo("Season S3 is over");
        news.readAgain();
        JsonNode korean = send(MockMvcRequestBuilders.get("/api/v1/news").param("lang", "ko"), null).getBody();
        assertThat(korean.get("items")).anyMatch(n -> n.get("title").asText().equals("시즌 S3 종료"));

        String later = clock.instant().plus(Duration.ofHours(1)).toString();
        assertThat(events(systemNews(key + "x", "PARTY", "{'en': 'A'}", "{'en': 'B'}", null)).text("refused.0.reason"))
                .contains("category");
        assertThat(events(systemNews(key + "y", "EVENT", "{'ko': 'only Korean'}", "{'en': 'B'}", null)).text("refused.0.reason"))
                .contains("en");
        assertThat(events(systemNews("", "EVENT", "{'en': 'A'}", "{'en': 'B'}", null)).text("refused.0.reason")).contains("sourceKey");
        assertThat(events(systemNews(key + "z", "EVENT", "{'en': 'A'}", "{'en': 'B'}", later)).getBody().get("refused")).isEmpty();
        assertThat(count("news WHERE source_key = ? AND publish_at > ?", key + "z", clock.instant())).as("at its time").isEqualTo(1);
        String past = clock.instant().minus(Duration.ofMinutes(1)).toString();
        assertThat(events(systemNews(key + "w", "EVENT", "{'en': 'A'}", "{'en': 'B'}", null, past)).getBody().get("refused"))
                .as("it came after its end: done, not shown").isEmpty();
        assertThat(count("news WHERE source_key = ?", key + "w")).isZero();

        String open = event(-NEXT_CONTEST.incrementAndGet(), "SystemNewsRequested", "{'sourceKey': '" + key + "-open',"
                + " 'category': 'EVENT', 'title': {'en': 'A weekend'}, 'body': {'en': 'Points'}, 'pinned': false, 'publishAt': null,"
                + " 'expireAt': null}");
        String cancel = event(-NEXT_CONTEST.incrementAndGet(), "SystemNewsRequested", "{'sourceKey': '" + key + "-cancel',"
                + " 'category': 'EVENT', 'title': {'en': 'Cancelled'}, 'body': {'en': 'No prizes'}, 'pinned': false, 'publishAt': null,"
                + " 'expireAt': null, 'ends': ['" + key + "-open', 'no-such-key']}");
        assertThat(events(open).getBody().get("refused")).isEmpty();
        assertThat(count("news WHERE source_key = ? AND expire_at IS NULL", key + "-open")).isEqualTo(1);
        assertThat(events(cancel).getBody().get("refused")).as("a key that isn't there ends nothing").isEmpty();
        assertThat(count("news WHERE source_key = ? AND expire_at <= ?", key + "-open", clock.instant())).as("ended by the cancel")
                .isEqualTo(1);
        assertThat(count("news WHERE source_key = ? AND expire_at IS NULL", key + "-cancel")).isEqualTo(1);
        news.readAgain();
        JsonNode shown = send(MockMvcRequestBuilders.get("/api/v1/news"), null).getBody();
        assertThat(shown.get("items")).noneMatch(n -> n.get("title").asText().equals("A weekend"))
                .anyMatch(n -> n.get("title").asText().equals("Cancelled"));
    }

    @Test
    void aContestBoxIsMadeOncePerPlayerAndContestAndARewardThatIsNoGiftMakesNone() throws Exception {
        long account = newPlayer(1, 0, 0);
        long contest = NEXT_CONTEST.incrementAndGet();
        String expires = clock.instant().plus(Duration.ofDays(14)).toString();
        assertThat(events(box(account, contest, "{'blue': 500, 'items': [{'code': 'MINE', 'qty': 2}]}", expires)).getBody().get("refused"))
                .isEmpty();
        assertThat(events(box(account, contest, "{'blue': 9999}", expires)).getBody().get("refused")).as("once per contest").isEmpty();
        JsonNode open = get(account, "/me/rewards").getBody();
        JsonNode box = null;
        for (JsonNode b : open.get("boxes")) {
            if (b.get("source").asText().equals("CONTEST")) {
                box = b;
            }
        }
        assertThat(box).isNotNull();
        assertThat(box.get("sourceRef").asText()).isEqualTo(Long.toString(contest));
        assertThat(box.at("/reward/blue").asInt()).isEqualTo(500);
        assertThat(box.get("expiresAt").asText()).isEqualTo(expires);
        Answer claim = post(account, "/me/rewards/" + box.get("id").asLong() + "/claim", "{}");
        assertThat(claim.getStatus()).as(claim.getBody().toString()).isEqualTo(200);
        assertThat(claim.text("wallet.blue")).isEqualTo("500");
        assertThat(events(box(account, contest, "{'blue': 500}", expires)).getBody().get("refused")).as("claimed: still once").isEmpty();
        assertThat(count("reward_box WHERE account_id = ? AND source = 'CONTEST'", account)).isEqualTo(1);

        long fresh = newAccount();
        assertThat(events(box(fresh, contest, "{'blue': 100}", null)).getBody().get("refused")).as("a player row is made").isEmpty();
        assertThat(count("reward_box WHERE account_id = ? AND source = 'CONTEST' AND expires_at IS NULL", fresh)).isEqualTo(1);
        assertThat(events(box(account, contest + 1, "{}", null)).getBody().get("refused")).as("no gift: no box, an ERROR in the log,"
                + " and the player's next events go on").isEmpty();
        assertThat(events(box(account, contest + 2, "{'items': [{'code': 'NOPE', 'qty': 1}]}", null)).getBody().get("refused"))
                .isEmpty();
        assertThat(events(box(account, contest + 3, "{'gold': 5}", null)).getBody().get("refused")).as("an unknown part: not a reward")
                .hasSize(1);
        assertThat(count("reward_box WHERE account_id = ? AND source = 'CONTEST'", account)).isEqualTo(1);
    }

    private Answer events(String... events) throws Exception {
        return send(MockMvcRequestBuilders.post("/internal/events").header("X-Internal-Token", "test-token"),
                "{'events': [" + String.join(",", events) + "]}");
    }

    /** The aggregate is the contest: one post that can't be shown holds back only the later ones of its contest. */
    private String systemNews(String key, String category, String title, String body, String publishAt) {
        return systemNews(key, category, title, body, publishAt, null);
    }

    /** The aggregate is minus the contest's id, apart from the accounts and guilds (D181). */
    private String systemNews(String key, String category, String title, String body, String publishAt, String expireAt) {
        return event(-NEXT_CONTEST.incrementAndGet(), "SystemNewsRequested", "{'sourceKey': '" + key + "', 'category': '" + category
                + "', 'title': " + title + ", 'body': " + body + ", 'pinned': false, 'publishAt': "
                + (publishAt == null ? "null" : "'" + publishAt + "'") + ", 'expireAt': "
                + (expireAt == null ? "null" : "'" + expireAt + "'") + "}");
    }

    private String box(long account, long contest, String reward, String expiresAt) {
        return event(account, "ContestRewardIssued", "{'contestId': " + contest + ", 'reward': " + reward + ", 'expiresAt': "
                + (expiresAt == null ? "null" : "'" + expiresAt + "'") + "}");
    }

    private String event(long account, String type, String payload) {
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': '" + type + "', 'aggregateId': " + account + ", 'occurredAt': '"
                + clock.instant() + "', 'payload': " + payload + "}";
    }
}
