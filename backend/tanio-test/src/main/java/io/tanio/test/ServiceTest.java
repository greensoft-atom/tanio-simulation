package io.tanio.test;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Base of the tests that send real requests through a whole service: security, controller, service, MySQL. Every service
 * has a class ApiTest that extends it. Events aren't sent by themselves here (tanio.events.every), a test does it by hand.
 */
@NeedsMySql
@SpringBootTest(properties = {"spring.main.banner-mode=off", "tanio.internal-token=test-token", "tanio.events.every=1h",
        "springdoc.api-docs.enabled=true"})
@Import(ServiceTest.Config.class)
@AutoConfigureMockMvc
public abstract class ServiceTest {

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected ObjectMapper json;
    @Autowired
    protected JdbcTemplate db;
    @Autowired
    protected TestClock clock;

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }
    }

    /** Only the name of the database is different from production, not the settings of the connection. */
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry settings) throws Exception {
        String name = TestDatabase.create();
        settings.add("spring.datasource.url", () -> "jdbc:mysql://${tanio.db.host}/" + name + "?${tanio.db.params}");
    }

    /** @param body JSON with ' instead of ", or null */
    protected Answer send(MockHttpServletRequestBuilder request, String body) throws Exception {
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body.replace('\'', '"'));
        }
        MockHttpServletResponse response = mvc.perform(request).andReturn().getResponse();
        return new Answer(response.getStatus(), json.readTree(response.getContentAsString(StandardCharsets.UTF_8)));
    }

    /** Sends the requests at the same moment. @param request makes the request number 0, 1, 2, … */
    protected static List<Answer> parallel(int count, IntFunction<Callable<Answer>> request) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        try {
            List<Callable<Answer>> requests = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                requests.add(request.apply(i));
            }
            List<Answer> answers = new ArrayList<>();
            for (Future<Answer> answer : pool.invokeAll(requests)) {
                answers.add(answer.get());
            }
            return answers;
        } finally {
            pool.shutdown();
        }
    }

    /** @param sql table and condition: "player WHERE account_id = ?" */
    protected int count(String sql, Object... values) {
        return db.queryForObject("SELECT COUNT(*) FROM " + sql, Integer.class, values);
    }
}
