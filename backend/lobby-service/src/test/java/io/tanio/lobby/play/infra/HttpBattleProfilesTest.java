package io.tanio.lobby.play.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.error.ApiException;
import io.tanio.lobby.StubHttp;
import io.tanio.lobby.play.application.BattleProfile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

/** The battle profile from player-service, against a stub; with a second instance when the first can't be reached. */
class HttpBattleProfilesTest {

    private static final String PATH = "/internal/players/42/battle-profile";
    private static final String PROFILE = "{'accountId': 42, 'nickname': 'Hero', 'tag': 1234, 'level': 31, 'vipLevel': 1, 'stars': 2,"
            + " 'bonusPct': [6, 0, 2, 4, 6, 4, 2, 0], 'classes': ['SimpleCanon', 'DoubleCanon'],"
            + " 'look': {'avatar': '', 'cannonShape': '', 'skin': 'SKIN_Tiger'}, 'profileVersion': 17, 'somethingNew': 1}";

    private final ObjectMapper json = Jackson2ObjectMapperBuilder.json().build();
    private StubHttp stub;

    @BeforeEach
    void start() throws Exception {
        stub = new StubHttp();
    }

    @AfterEach
    void stop() {
        stub.close();
    }

    @Test
    void theProfileWithTheInternalToken() {
        stub.answer("GET", PATH, 200, PROFILE);
        BattleProfile profile = profiles(stub.url() + "/").get(42);
        assertThat(profile.getNickname()).isEqualTo("Hero");
        assertThat(profile.getBonusPct()).containsExactly(6.0, 0.0, 2.0, 4.0, 6.0, 4.0, 2.0, 0.0);
        assertThat(profile.getClasses()).containsExactly("SimpleCanon", "DoubleCanon");
        assertThat(profile.getLook().getSkin()).isEqualTo("SKIN_Tiger");
        assertThat(profile.getProfileVersion()).isEqualTo(17);
        assertThat(stub.calls.get(0).getToken()).isEqualTo("test-token");
    }

    @Test
    void theNextInstanceWhenOneCantBeReached() throws Exception {
        stub.answer("GET", PATH, 200, PROFILE);
        String nobody = StubHttp.nobodyListens();
        assertThat(profiles(nobody + ", " + stub.url()).get(42).getLevel()).isEqualTo(31);
        assertThat(code(() -> profiles(nobody).get(42))).isEqualTo("503/PLAY_UNAVAILABLE");
    }

    @Test
    void aBannedAccount() {
        stub.answer("GET", PATH, 403, "{'error': {'code': 'AUTH_BANNED', 'message': 'banned'}}");
        assertThatThrownBy(() -> profiles(stub.url()).get(42)).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getCode()).isEqualTo("AUTH_BANNED");
        });
    }

    @Test
    void anyOtherAnswerMeansTryAgainLater() {
        stub.answer("GET", PATH, 500, "{'error': {'code': 'INTERNAL'}}");
        assertThat(code(() -> profiles(stub.url()).get(42))).isEqualTo("503/PLAY_UNAVAILABLE");
        stub.answer("GET", PATH, 403, "{'error': {'code': 'AUTH_REQUIRED'}}");
        assertThat(code(() -> profiles(stub.url()).get(42))).as("a wrong internal token").isEqualTo("503/PLAY_UNAVAILABLE");
        stub.answer("GET", PATH, 200, "not json");
        assertThat(code(() -> profiles(stub.url()).get(42))).isEqualTo("503/PLAY_UNAVAILABLE");
        stub.answer("GET", PATH, 500, "{'error': {'code': 'INTERNAL'}}");
        assertThat(code(() -> profiles(stub.url() + "," + stub.url()).get(42))).as("an answer is final, no second try").isEqualTo("503/PLAY_UNAVAILABLE");
        assertThat(stub.calls).hasSize(4);
    }

    @Test
    void anEmptyAddressStopsTheStart() {
        assertThatThrownBy(() -> profiles(" , ")).isInstanceOf(IllegalStateException.class);
    }

    private HttpBattleProfiles profiles(String urls) {
        return new HttpBattleProfiles(new RestTemplateBuilder(), json, urls, "test-token");
    }

    private static String code(Runnable call) {
        try {
            call.run();
        } catch (ApiException e) {
            return e.getStatus().value() + "/" + e.getCode();
        }
        return "no error";
    }
}
