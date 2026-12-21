package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.tanio.common.data.Settings;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Real requests through the whole service: security, controller, services, MySQL. */
@SpringBootTest(properties = "spring.main.banner-mode=off")
@AutoConfigureMockMvc
@EnabledIf("io.tanio.player.TestDatabase#isAvailable")
class PlayerApiTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate db;
    @Autowired
    private Settings settings;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry settings) throws Exception {
        TestDatabase.createFor(settings);
    }

    @Test
    void theFirstRequestCreatesThePlayerOnce() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<String>> answers = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            answers.add(pool.submit(() -> mvc.perform(get("/api/v1/me").with(player(1))).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()));
        }
        String first = answers.get(0).get();
        assertThat(first).contains("\"accountId\":1,\"nickname\":\"Tank").contains("\"wallet\":{\"blue\":0,\"red\":0}").contains("\"freeClassChoices\":1");
        for (Future<String> answer : answers) {
            assertThat(answer.get()).isEqualTo(first);
        }
        pool.shutdown();
        for (String table : new String[] {"player", "loadout", "player_login_calendar"}) {
            assertThat(db.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE account_id = 1", Integer.class)).as(table).isEqualTo(1);
        }
    }

    @Test
    void adminEndpointsOfThisService() throws Exception {
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/player/status").with(player(1))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/player/status").with(admin())).andExpect(status().isOk()).andExpect(jsonPath("$.service").value("player"));
        assertThat(settings.getInt("bonus.cap-pct")).isEqualTo(25);
        mvc.perform(put("/api/v1/admin/player/settings/bonus.cap-pct").with(admin()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"value\": 30, \"reason\": \"balance test\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.updatedBy").value(99));
        assertThat(settings.getInt("bonus.cap-pct")).as("works at once, without waiting for the cache").isEqualTo(30);
        mvc.perform(get("/api/v1/admin/player/audit").with(admin())).andExpect(jsonPath("$.items[0].details.old").value(25))
                .andExpect(jsonPath("$.items[0].reason").value("balance test"));
    }

    private static RequestPostProcessor player(long accountId) {
        return jwt().jwt(t -> t.subject(String.valueOf(accountId))).authorities(new SimpleGrantedAuthority("ROLE_PLAYER"));
    }

    private static RequestPostProcessor admin() {
        return jwt().jwt(t -> t.subject("99")).authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
}
