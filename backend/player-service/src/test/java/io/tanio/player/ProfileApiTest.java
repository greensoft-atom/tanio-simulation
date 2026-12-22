package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Nickname, birthday, the public card and the rules for the client (D108, D109). */
class ProfileApiTest extends ApiTest {

    @Test
    void chooseANickname() throws Exception {
        long account = newPlayer(1, 0, 0);
        String tag = get(account, "/me").text("tag");
        assertThat(get(account, "/me").at("nextNicknameChange").isNull()).as("the first change at once").isTrue();

        Answer renamed = nickname(account, "Hero" + account);
        assertThat(renamed.text("nickname")).isEqualTo("Hero" + account);
        assertThat(renamed.text("tag")).as("the tag stays when it's free").isEqualTo(tag);
        assertThat(Instant.parse(renamed.text("nextNicknameChange"))).isAfter(clock.instant().plus(Duration.ofDays(29)));
        assertThat(nickname(account, "Hero" + account).getStatus()).as("the same again, after a lost answer").isEqualTo(200);
        assertThat(nickname(account, "Other" + account).errorCode()).isEqualTo("NICKNAME_TOO_SOON");
        assertThat(get(account, "/me").text("nickname")).isEqualTo("Hero" + account);
        assertThat(player("profile_version", account)).as("others see it").isEqualTo(2);

        clock.goForward(Duration.ofDays(30));
        assertThat(nickname(account, "Other" + account).getStatus()).isEqualTo(200);
    }

    @Test
    void wrongNicknames() throws Exception {
        long account = newPlayer(1, 0, 0);
        for (String wrong : new String[] {"A", "Tank Hero", "Tank#0042", "~1234", "12345", "a2345678901234567"}) {
            assertThat(nickname(account, wrong).errorCode()).as(wrong).isEqualTo("NICKNAME_INVALID");
        }
        for (String blocked : new String[] {"TheAdmin", "ad_min", "GM", "운영자님"}) {
            assertThat(nickname(account, blocked).errorCode()).as(blocked).isEqualTo("NICKNAME_NOT_ALLOWED");
        }
        assertThat(nickname(account, "Dogma" + account).getStatus()).as("gm only as the whole name").isEqualTo(200);
    }

    @Test
    void theSameNameGetsAnotherTag() throws Exception {
        long first = newPlayer(1, 0, 0);
        long second = newPlayer(1, 0, 0);
        db.update("UPDATE player SET tag = 42 WHERE account_id IN (?, ?)", first, second);
        String name = "Twin" + first;
        assertThat(nickname(first, name).text("tag")).isEqualTo("0042");
        assertThat(nickname(second, name.toLowerCase()).text("tag")).as("upper and lower case are the same name").isNotEqualTo("0042");
    }

    @Test
    void birthdayOnce() throws Exception {
        long account = newPlayer(1, 0, 0);
        assertThat(birthday(account, 2, 30).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(birthday(account, 13, 1).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(birthday(account, 2, 29).text("day")).isEqualTo("29");
        assertThat(birthday(account, 2, 29).getStatus()).as("the same again").isEqualTo(200);
        assertThat(birthday(account, 7, 21).errorCode()).isEqualTo("BIRTHDAY_ALREADY_SET");
        assertThat(get(account, "/me").getBody().get("birthday").toString()).isEqualTo("{\"month\":2,\"day\":29}");
    }

    @Test
    void thePublicCard() throws Exception {
        long account = newPlayer(12, 500, 7);
        long viewer = newPlayer(1, 0, 0);
        JsonNode card = get(viewer, "/players/" + account).getBody();
        assertThat(card.get("level").asInt()).isEqualTo(12);
        assertThat(card.get("grade").asInt()).isEqualTo(3);
        assertThat(card.get("tag").asText()).hasSize(4);
        assertThat(card.has("look") && card.has("cannon")).isTrue();
        assertThat(card.has("wallet") || card.has("birthday")).as("nothing private").isFalse();
        assertThat(get(viewer, "/players/99999999").errorCode()).isEqualTo("PLAYER_NOT_FOUND");
    }

    @Test
    void theRulesForTheClient() throws Exception {
        long account = newPlayer(1, 0, 0);
        JsonNode body = get(account, "/progression/rules").getBody();
        assertThat(body.get("levels")).hasSize(100);
        assertThat(body.at("/levels/99/expToNext").asLong()).as("the highest level").isZero();
        assertThat(body.at("/levels/5/giftBlue").asLong()).as("level 6: grade 2").isEqualTo(100);
        assertThat(body.get("features")).hasSize(80);
        assertThat(body.get("tankClasses")).hasSize(31);
        assertThat(body.at("/tankClasses/0/free").asBoolean()).isTrue();
        assertThat(body.at("/arenaGem/bluePerGem").asInt()).isEqualTo(5);

        String etag = rules(null).getHeader(HttpHeaders.ETAG);
        assertThat(etag).isNotEmpty();
        assertThat(rules(etag).getStatus()).as("nothing changed").isEqualTo(304);
    }

    @Test
    void anAdminResetsABadName() throws Exception {
        long account = newPlayer(1, 0, 0);
        nickname(account, "Rude" + account);
        assertThat(post(ADMIN, "/admin/player/players/" + account + "/nickname-reset", "{}").errorCode()).isEqualTo("VALIDATION_FAILED");
        Answer reset = post(ADMIN, "/admin/player/players/" + account + "/nickname-reset", "{'reason': 'ticket 9: rude name'}");
        assertThat(reset.text("player.name")).startsWith("Tank");
        assertThat(get(ADMIN, "/admin/player/audit?targetType=ACCOUNT&targetId=" + account).getBody().at("/items/0/details/old").asText())
                .startsWith("Rude" + account + "#");
        assertThat(nickname(account, "Nice" + account).getStatus()).as("the next change at once").isEqualTo(200);
    }

    private MockHttpServletResponse rules(String knownTag) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.get("/api/v1/progression/rules").with(SecurityMockMvcRequestPostProcessors.jwt());
        if (knownTag != null) {
            request.header(HttpHeaders.IF_NONE_MATCH, knownTag);
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    private Answer nickname(long account, String nickname) throws Exception {
        return put(account, "/me/nickname", "{'nickname': '" + nickname + "'}");
    }

    private Answer birthday(long account, int month, int day) throws Exception {
        return put(account, "/me/birthday", "{'month': " + month + ", 'day': " + day + "}");
    }
}
