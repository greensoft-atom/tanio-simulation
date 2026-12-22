package io.tanio.identity;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import io.tanio.identity.account.application.AccountService;
import io.tanio.test.Answer;
import io.tanio.test.ServiceTest;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Base of the tests of this service: requests with real access tokens, because this service makes them. */
abstract class ApiTest extends ServiceTest {

    static final String PASSWORD = "secret-123";
    private static final AtomicInteger NUMBER = new AtomicInteger();

    @Autowired
    AccountService accounts;

    @DynamicPropertySource
    static void receiver(DynamicPropertyRegistry settings) {
        // Nobody listens on port 1, so the second address is used: that's how two instances of a service work.
        settings.add("tanio.events.receivers.player", () -> "http://127.0.0.1:1," + TestReceiver.INSTANCE.address());
        settings.add("tanio.events.receivers.lobby", TestReceiver.INSTANCE::address);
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
        return send(request, body);
    }

    Answer register(String name) throws Exception {
        return post("/auth/register", null, "{'username': '" + name + "', 'password': '" + PASSWORD + "'}");
    }

    /** A new account that is logged in. */
    User newUser() throws Exception {
        String name = "user_" + NUMBER.incrementAndGet();
        return login(register(name).at("accountId").asLong(), name);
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
        return loginWith(name, password, "1.0.0");
    }

    Answer loginWith(String name, String password, String clientVersion) throws Exception {
        return post("/auth/login", null, "{'username': '" + name + "', 'password': '" + password + "', 'clientVersion': '" + clientVersion + "'}");
    }

    Answer refresh(String refreshToken) throws Exception {
        return post("/auth/refresh", null, "{'refreshToken': '" + refreshToken + "'}");
    }

    Answer refreshWith(String refreshToken, String clientVersion) throws Exception {
        return post("/auth/refresh", null, "{'refreshToken': '" + refreshToken + "', 'clientVersion': '" + clientVersion + "'}");
    }

    /** Through the admin API. @param value JSON, for example 1 or '1.0.0' */
    Answer setting(User admin, String name, String value) throws Exception {
        return send(HttpMethod.PUT, "/admin/identity/settings/" + name, admin.getAccessToken(), "{'value': " + value + ", 'reason': 'ticket 1234'}");
    }

    /** The session id is the first part of the refresh token. */
    static long sessionOf(User user) {
        return Long.parseLong(user.getRefreshToken().substring(0, user.getRefreshToken().indexOf('.')));
    }
}
