package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.lobby.social.application.CatalogService;
import io.tanio.test.Answer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** GET /social/catalog and the admin switch (lobby.md §9, D140; the guild battle commands: guild.md §4, D173). */
class CatalogApiTest extends ApiTest {

    @Autowired
    CatalogService catalogService;

    @AfterEach
    void everythingOnAgain() {
        db.update("UPDATE chat_phrase SET enabled = TRUE");
        db.update("UPDATE emoticon SET enabled = TRUE");
        db.update("UPDATE guild_command SET enabled = TRUE");
        catalogService.changed();
    }

    @Test
    void theCatalogHasPhrasesInTwoLanguagesAndEmotesWithAVersion() throws Exception {
        Answer catalog = get(newAccount(), "/social/catalog");
        assertThat(catalog.at("phrases").size()).isEqualTo(20);
        assertThat(catalog.at("emotes").size()).isEqualTo(12);
        assertThat(catalog.text("phrases.0.code")).isEqualTo("HELLO");
        assertThat(catalog.text("phrases.0.text.ko")).isEqualTo("안녕하세요!");
        assertThat(catalog.text("emotes.0.sprite")).isEqualTo("emote_smile");
        assertThat(catalog.at("commands").size()).isEqualTo(10);
        assertThat(catalog.text("commands.0.code")).isEqualTo("ATTACK");
        assertThat(catalog.text("commands.0.text.en")).isEqualTo("Attack here!");
        assertThat(catalog.at("commands.0.needsPing").asBoolean()).isTrue();
        assertThat(catalog.at("commands.3.needsPing").asBoolean()).as("FOLLOW_ME").isFalse();
        assertThat(catalog.text("version")).hasSize(16);

        MockHttpServletResponse first = catalog(null);
        assertThat(first.getHeader(HttpHeaders.ETAG)).isEqualTo("\"" + catalog.text("version") + "\"");
        assertThat(catalog(first.getHeader(HttpHeaders.ETAG)).getStatus()).as("nothing changed").isEqualTo(304);
    }

    @Test
    void anAdminSwitchesAnEntryOffAndTheVersionChanges() throws Exception {
        String before = get(newAccount(), "/social/catalog").text("version");
        Answer off = put(ADMIN, "/admin/lobby/catalog/phrases/3", "{'enabled': false, 'reason': 'a bad translation'}");
        assertThat(off.text("found")).isEqualTo("true");
        Answer catalog = get(newAccount(), "/social/catalog");
        assertThat(catalog.at("phrases").size()).isEqualTo(19);
        assertThat(catalog.text("version")).isNotEqualTo(before);
        assertThat(count("admin_audit WHERE action = 'CATALOG_CHANGE' AND target_id = '3'")).isPositive();

        assertThat(put(ADMIN, "/admin/lobby/catalog/emotes/999", "{'enabled': false, 'reason': 'no such one'}").text("found"))
                .isEqualTo("false");
        String withPhrase = catalog.text("version");
        assertThat(put(ADMIN, "/admin/lobby/catalog/commands/7", "{'enabled': false, 'reason': 'no dominator A on the new map'}")
                .text("found")).isEqualTo("true");
        Answer commands = get(newAccount(), "/social/catalog");
        assertThat(commands.at("commands").size()).isEqualTo(9);
        assertThat(commands.text("version")).isNotEqualTo(withPhrase);
        assertThat(count("admin_audit WHERE action = 'CATALOG_CHANGE' AND target_type = 'GUILD_COMMAND' AND target_id = '7'"))
                .isEqualTo(1);
        assertThat(put(ADMIN, "/admin/lobby/catalog/tanks/1", "{'enabled': false, 'reason': 'wrong kind'}").getStatus())
                .isEqualTo(404);
        assertThat(put(newAccount(), "/admin/lobby/catalog/emotes/1", "{'enabled': false, 'reason': 'not an admin'}").getStatus())
                .isEqualTo(403);
    }

    private MockHttpServletResponse catalog(String knownTag) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.get("/api/v1/social/catalog")
                .with(SecurityMockMvcRequestPostProcessors.jwt());
        if (knownTag != null) {
            request.header(HttpHeaders.IF_NONE_MATCH, knownTag);
        }
        return mvc.perform(request).andReturn().getResponse();
    }
}
