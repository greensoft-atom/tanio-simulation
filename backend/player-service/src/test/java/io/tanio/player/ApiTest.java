package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntFunction;
import lombok.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Base of the tests that send real requests through the whole service: security, controller, service, MySQL. Every
 * test class needs its own {@code @EnabledIf}, because JUnit doesn't take it from the base class.
 */
@SpringBootTest(properties = {"spring.main.banner-mode=off", "tanio.internal-token=test-token"})
@AutoConfigureMockMvc
abstract class ApiTest {

    static final long ADMIN = 999_999;
    private static final AtomicLong NEXT_ACCOUNT = new AtomicLong(1000);

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    JdbcTemplate db;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry settings) throws Exception {
        TestDatabase.createFor(settings);
    }

    /** One answer: HTTP status and JSON body. */
    @Value
    static class Answer {
        int status;
        JsonNode body;

        String text(String field) {
            return body.at("/" + field.replace('.', '/')).asText();
        }

        String errorCode() {
            return text("error.code");
        }
    }

    /** @param values for places like {name} in the path; they're written correctly for a URL */
    Answer get(long account, String path, Object... values) throws Exception {
        return send(HttpMethod.GET, account, path, null, null, values);
    }

    /** With a new Idempotency-Key. */
    Answer post(long account, String path, String body) throws Exception {
        return post(account, path, UUID.randomUUID().toString(), body);
    }

    Answer post(long account, String path, String key, String body) throws Exception {
        return send(HttpMethod.POST, account, path, key, body);
    }

    Answer send(HttpMethod method, long account, String path, String key, String body, Object... values) throws Exception {
        MockHttpServletRequestBuilder request = request(method, "/api/v1" + path, values).with(jwt().jwt(t -> t.subject(String.valueOf(account)))
                .authorities(new SimpleGrantedAuthority(account == ADMIN ? "ROLE_ADMIN" : "ROLE_PLAYER")));
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return send(request, body);
    }

    Answer send(MockHttpServletRequestBuilder request, String body) throws Exception {
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body.replace('\'', '"'));
        }
        MockHttpServletResponse response = mvc.perform(request).andReturn().getResponse();
        return new Answer(response.getStatus(), json.readTree(response.getContentAsString(StandardCharsets.UTF_8)));
    }

    long newPlayer(int level, long blue, long red) throws Exception {
        long account = NEXT_ACCOUNT.incrementAndGet();
        assertThat(get(account, "/me").getStatus()).isEqualTo(200);
        db.update("UPDATE player SET level = ? WHERE account_id = ?", level, account);
        db.update("UPDATE wallet SET balance = IF(currency = 'BLUE', ?, ?) WHERE account_id = ?", blue, red, account);
        return account;
    }

    /** Sends the requests at the same moment. */
    static List<Answer> parallel(int count, IntFunction<Request> request) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        List<Future<Answer>> running = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Request one = request.apply(i);
            running.add(pool.submit(one::send));
        }
        List<Answer> answers = new ArrayList<>();
        for (Future<Answer> answer : running) {
            answers.add(answer.get());
        }
        pool.shutdown();
        return answers;
    }

    interface Request {
        Answer send() throws Exception;
    }

    int count(String sql, Object... values) {
        return db.queryForObject("SELECT COUNT(*) FROM " + sql, Integer.class, values);
    }

    String wallet(long account) {
        return db.queryForList("SELECT balance FROM wallet WHERE account_id = ? ORDER BY currency", Long.class, account).toString();
    }
}
