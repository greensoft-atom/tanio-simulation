package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** News (liveops.md §4, D159): without a token, from memory, per language; written by an admin. */
class NewsApiTest extends ApiTest {

    /** The items of one test would be in the lists of the next ones. */
    @AfterEach
    void takeTheNewsAway() {
        db.update("UPDATE news SET status = 'DRAFT'");
    }

    @Test
    void playersSeePublishedNewsWithoutLoginPinnedFirstInTheirLanguage() throws Exception {
        long older = news("'category': 'UPDATE', 'title': {'en': 'Older', 'ko': '이전'}, 'body': {'en': 'Text A'}, 'status': 'PUBLISHED',"
                + " 'publishAt': '" + clock.instant().minus(Duration.ofHours(2)) + "'");
        long pinned = news("'category': 'NOTICE', 'title': {'en': 'Pinned'}, 'body': {'en': 'Text B', 'ko': '본문 B'}, 'pinned': true,"
                + " 'status': 'PUBLISHED', 'publishAt': '" + clock.instant().minus(Duration.ofHours(3)) + "'");
        long newer = news("'category': 'EVENT', 'title': {'en': 'Newer'}, 'body': {'en': 'Text C'}, 'status': 'PUBLISHED',"
                + " 'imageUrl': 'https://cdn.example.com/a.png'");
        news("'category': 'EVENT', 'title': {'en': 'Draft'}, 'body': {'en': 'Not yet'}, 'status': 'DRAFT'");

        JsonNode korean = list("ko").get("items");
        assertThat(ids(korean)).startsWith(pinned).containsSubsequence(pinned, newer, older);
        assertThat(korean.findValuesAsText("title")).doesNotContain("Draft");
        assertThat(item(korean, older).get("title").asText()).isEqualTo("이전");
        assertThat(item(korean, newer).get("title").asText()).as("English if there's no Korean").isEqualTo("Newer");
        assertThat(korean.get(0).get("body").isNull()).as("the list has no body").isTrue();
        assertThat(item(korean, newer).get("imageUrl").asText()).isEqualTo("https://cdn.example.com/a.png");
        assertThat(item(list("xx").get("items"), older).get("title").asText()).as("an unknown language is English").isEqualTo("Older");

        JsonNode one = anonymous(MockMvcRequestBuilders.get("/api/v1/news/" + pinned).param("lang", "ko")).getBody();
        assertThat(one.get("body").asText()).isEqualTo("본문 B");
    }

    @Test
    void scheduledAndRunOutItemsAreNotShown() throws Exception {
        long later = news("'category': 'EVENT', 'title': {'en': 'Later'}, 'body': {'en': 'Soon'}, 'status': 'PUBLISHED',"
                + " 'publishAt': '" + clock.instant().plus(Duration.ofMinutes(10)) + "'");
        long ending = news("'category': 'EVENT', 'title': {'en': 'Ending'}, 'body': {'en': 'Bye'}, 'status': 'PUBLISHED',"
                + " 'expireAt': '" + clock.instant().plus(Duration.ofMinutes(5)) + "'");
        assertThat(ids(list("en").get("items"))).contains(ending).doesNotContain(later);
        assertThat(anonymous(MockMvcRequestBuilders.get("/api/v1/news/" + later)).errorCode()).isEqualTo("NEWS_NOT_FOUND");
        clock.goForward(Duration.ofMinutes(11));
        assertThat(ids(list("en").get("items"))).contains(later).doesNotContain(ending);
    }

    @Test
    void theListIsSentOnlyIfItChangedAndADraftDisappears() throws Exception {
        long item = news("'category': 'NOTICE', 'title': {'en': 'Hello'}, 'body': {'en': 'World'}, 'status': 'PUBLISHED'");
        MockHttpServletResponse first = raw(null);
        String tag = first.getHeader(HttpHeaders.ETAG);
        assertThat(raw(tag).getStatus()).isEqualTo(304);

        Answer draft = put(ADMIN, "/admin/player/news/" + item, "{'category': 'NOTICE', 'title': {'en': 'Hello'}, 'body': {'en': 'World'},"
                + " 'pinned': false, 'status': 'DRAFT', 'reason': 'not ready'}");
        assertThat(draft.getStatus()).isEqualTo(200);
        assertThat(draft.text("publishAt")).as("kept").isEqualTo(get(ADMIN, "/admin/player/news/" + item).text("publishAt"));
        assertThat(raw(tag).getStatus()).isEqualTo(200);
        assertThat(ids(list("en").get("items"))).doesNotContain(item);
        assertThat(count("admin_audit WHERE action = 'NEWS_CHANGE' AND target_id = ?", Long.toString(item))).isEqualTo(1);
        assertThat(get(ADMIN, "/admin/player/news").getBody().get("items").findValuesAsText("status")).contains("DRAFT");
    }

    @Test
    void anOldTokenDoesntStopTheNews() throws Exception {
        Answer answer = anonymous(MockMvcRequestBuilders.get("/api/v1/news").header(HttpHeaders.AUTHORIZATION, "Bearer an.expired.token"));
        assertThat(answer.getStatus()).isEqualTo(200);
        assertThat(anonymous(MockMvcRequestBuilders.get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer an.expired.token"))
                .errorCode()).as("everywhere else it counts").isEqualTo("AUTH_REQUIRED");
    }

    @Test
    void aDraftThatIsPublishedLaterIsNew() throws Exception {
        long item = news("'category': 'EVENT', 'title': {'en': 'Written Monday'}, 'body': {'en': 'x'}, 'status': 'DRAFT'");
        String written = get(ADMIN, "/admin/player/news/" + item).text("publishAt");
        clock.goForward(Duration.ofDays(4));
        Answer published = put(ADMIN, "/admin/player/news/" + item, "{'category': 'EVENT', 'title': {'en': 'Written Monday'},"
                + " 'body': {'en': 'x'}, 'pinned': false, 'status': 'PUBLISHED', 'reason': 'ready'}");
        assertThat(Instant.parse(published.text("publishAt"))).isAfter(Instant.parse(written).plus(Duration.ofDays(3)));
    }

    @Test
    void theAdminApiRefusesWrongItems() throws Exception {
        assertThat(newNews("'category': 'NOTICE', 'title': {'en': 'X'}, 'body': {'en': 'Y'}, 'status': 'PUBLISHED',"
                + " 'imageUrl': 'http://plain.example.com/a.png'").errorCode()).isEqualTo("NEWS_INVALID");
        assertThat(newNews("'category': 'NOTICE', 'title': {'ko': '제목'}, 'body': {'en': 'Y'}, 'status': 'PUBLISHED'")
                .text("error.message")).contains("English");
        assertThat(newNews("'category': 'NOTICE', 'title': {'en': '" + repeat('x', 81) + "'}, 'body': {'en': 'Y'}, 'status': 'PUBLISHED'")
                .text("error.message")).contains("at most 80");
        assertThat(newNews("'category': 'NOTICE', 'title': {'en': 'X'}, 'body': {'en': 'Y', 'fr': 'Z'}, 'status': 'PUBLISHED'")
                .text("error.message")).contains("not fr");
        Instant now = clock.instant();
        assertThat(newNews("'category': 'NOTICE', 'title': {'en': 'X'}, 'body': {'en': 'Y'}, 'status': 'PUBLISHED', 'publishAt': '" + now
                + "', 'expireAt': '" + now.minusSeconds(1) + "'").text("error.message")).contains("expireAt");
        assertThat(get(newPlayer(1, 0, 0), "/admin/player/news").getStatus()).as("not for players").isEqualTo(403);
    }

    // ---------------------------------------------------------------- helpers

    private Answer newNews(String fields) throws Exception {
        return post(ADMIN, "/admin/player/news", "{" + fields + (fields.contains("'pinned'") ? "" : ", 'pinned': false")
                + ", 'reason': 'only a test'}");
    }

    private long news(String fields) throws Exception {
        Answer answer = newNews(fields);
        assertThat(answer.getStatus()).as(answer.getBody().toString()).isEqualTo(200);
        return answer.at("id").asLong();
    }

    private JsonNode list(String language) throws Exception {
        Answer answer = anonymous(MockMvcRequestBuilders.get("/api/v1/news").param("lang", language));
        assertThat(answer.getStatus()).isEqualTo(200);
        return answer.getBody();
    }

    private Answer anonymous(MockHttpServletRequestBuilder request) throws Exception {
        return send(request, null);
    }

    private MockHttpServletResponse raw(String tag) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.get("/api/v1/news");
        if (tag != null) {
            request.header(HttpHeaders.IF_NONE_MATCH, tag);
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    private static JsonNode item(JsonNode items, long id) {
        for (JsonNode item : items) {
            if (item.get("id").asLong() == id) {
                return item;
            }
        }
        throw new AssertionError("no item " + id + " in " + items);
    }

    private static Long[] ids(JsonNode items) {
        Long[] ids = new Long[items.size()];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = items.get(i).get("id").asLong();
        }
        return ids;
    }

    private static String repeat(char c, int times) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < times; i++) {
            text.append(c);
        }
        return text.toString();
    }
}
