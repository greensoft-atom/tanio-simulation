package io.tanio.identity;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.identity.account.application.AccountService;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Base of the tests that send real requests through the whole service: security, controller, service, MySQL. Every
 * test class needs its own {@code @EnabledIf}, because JUnit doesn't take it from the base class.
 */
@SpringBootTest(properties = {"spring.main.banner-mode=off", "tanio.internal-token=test-token", "tanio.events.every=1h"})
@Import(ApiTest.Config.class)
@AutoConfigureMockMvc
abstract class ApiTest {

    static final String PASSWORD = "secret-123";
    private static final AtomicInteger NUMBER = new AtomicInteger();

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    JdbcTemplate db;
    @Autowired
    TestClock clock;
    @Autowired
    AccountService accounts;

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry settings) throws Exception {
        TestDatabase.createFor(settings);
        // Nobody listens on port 1, so the second address is used: that's how two instances of a service work.
        settings.add("tanio.events.receivers.player", () -> "http://127.0.0.1:1," + TestReceiver.INSTANCE.address());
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

    @Value
    static class User {
        long id;
        String name;
        String accessToken;
        String refreshToken;
    }

    Answer get(String path, String accessToken) throws Exception {
        return send(HttpMethod.GET, path, accessToken, null);
    }

    Answer post(String path, String accessToken, String body) throws Exception {
        return send(HttpMethod.POST, path, accessToken, body);
    }

    Answer send(HttpMethod method, String path, String accessToken, String body) throws Exception {
        MockHttpServletRequestBuilder request = request(method, "/api/v1" + path);
        if (accessToken != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body.replace('\'', '"'));
        }
        MockHttpServletResponse response = mvc.perform(request).andReturn().getResponse();
        return new Answer(response.getStatus(), json.readTree(response.getContentAsString(StandardCharsets.UTF_8)));
    }

    /** A new account that is logged in. */
    User newUser() throws Exception {
        String name = "user_" + NUMBER.incrementAndGet();
        long id = post("/auth/register", null, "{'username': '" + name + "', 'password': '" + PASSWORD + "'}").getBody().get("accountId").asLong();
        return login(id, name);
    }

    User newAdmin() throws Exception {
        User user = newUser();
        db.update("UPDATE account SET role = 'ADMIN' WHERE id = ?", user.getId());
        return login(user.getId(), user.getName());
    }

    User login(long id, String name) throws Exception {
        Answer answer = login(name, PASSWORD);
        return new User(id, name, answer.text("accessToken"), answer.text("refreshToken"));
    }

    Answer login(String name, String password) throws Exception {
        return post("/auth/login", null, "{'username': '" + name + "', 'password': '" + password + "', 'clientVersion': '1.0.0'}");
    }

    Answer refresh(String refreshToken) throws Exception {
        return post("/auth/refresh", null, "{'refreshToken': '" + refreshToken + "'}");
    }
}
