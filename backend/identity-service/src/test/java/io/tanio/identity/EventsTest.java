package io.tanio.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.TimeUuid;
import io.tanio.common.events.OutboxRelay;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/** How events leave this service. The relay is started by hand here, and the receiver is {@link TestReceiver}. */
@EnabledIf("io.tanio.identity.TestDatabase#isAvailable")
class EventsTest extends ApiTest {

    private static final String REASON = "{'reason': 'ticket 1234'}";

    @Autowired
    private List<OutboxRelay> relays;
    @Autowired
    private ThreadPoolTaskScheduler scheduler;
    private final TestReceiver receiver = TestReceiver.INSTANCE;

    @BeforeEach
    void empty() {
        clock.goForward(Duration.ofSeconds(10)); // the end of a pause that another test caused
        db.update("DELETE FROM outbox");
        receiver.reset();
    }

    @Test
    void registrationAndBanAreEvents() throws Exception {
        User admin = newAdmin();
        User player = newUser();
        post("/admin/identity/accounts/" + player.getId() + "/ban", admin.getAccessToken(), REASON);
        post("/admin/identity/accounts/" + player.getId() + "/unban", admin.getAccessToken(), REASON);
        assertThat(payloads(player)).containsExactly("{}", "{\"status\": \"BANNED\"}", "{\"status\": \"ACTIVE\"}");
        relay();
        assertThat(receiver.arrived).containsExactly("AccountRegistered:" + admin.getId(), "AccountRegistered:" + player.getId(),
                "AccountStatusChanged:" + player.getId(), "AccountStatusChanged:" + player.getId());
        assertThat(receiver.lastToken).isEqualTo("test-token");
        assertThat(count("SENT")).isEqualTo(4);
        relay();
        assertThat(receiver.arrived).as("nothing is sent twice").hasSize(4);
    }

    @Test
    void theEndOfATimedBanIsAnEvent() throws Exception {
        User admin = newAdmin();
        User player = newUser();
        post("/admin/identity/accounts/" + player.getId() + "/ban", admin.getAccessToken(),
                "{'reason': 'ticket 1234', 'until': '" + clock.instant().plus(Duration.ofHours(1)) + "'}");
        clock.goForward(Duration.ofHours(1));
        accounts.endExpiredBans();
        assertThat(payloads(player)).last().isEqualTo("{\"status\": \"ACTIVE\"}");
    }

    @Test
    void aRefusedRegistrationHasNoEvent() throws Exception {
        User player = newUser();
        assertThat(post("/auth/register", null, "{'username': '" + player.getName() + "', 'password': '" + PASSWORD + "'}").errorCode())
                .isEqualTo("AUTH_USERNAME_TAKEN");
        assertThat(count("PENDING")).isEqualTo(1);
    }

    @Test
    void aRefusedEventStopsOnlyItsOwnAccount() {
        receiver.refuse.add(1L);
        event(1, "A");
        event(1, "B");
        event(2, "C");
        relay();
        assertThat(receiver.arrived).containsExactly("A:1", "C:2");
        relay();
        assertThat(receiver.arrived).as("the next attempt is in 2 seconds").hasSize(2);

        receiver.refuse.clear();
        event(2, "D");
        clock.goForward(Duration.ofSeconds(2));
        relay();
        assertThat(receiver.arrived).containsExactly("A:1", "C:2", "A:1", "B:1", "D:2");
        assertThat(count("SENT")).isEqualTo(4);
    }

    @Test
    void after20RefusalsAnAdminMustHelp() throws Exception {
        User admin = newAdmin();
        db.update("DELETE FROM outbox");
        receiver.refuse.add(1L);
        event(1, "A");
        for (int i = 0; i < 25; i++) {
            relay();
            clock.goForward(Duration.ofMinutes(5));
        }
        assertThat(receiver.arrived).hasSize(20);
        event(1, "B");
        receiver.refuse.clear();
        relay();
        assertThat(receiver.arrived).as("a dead event doesn't block the later ones for ever").last().isEqualTo("B:1");

        String token = login(admin.getId(), admin.getName()).getAccessToken(); // two hours have passed
        JsonNode dead = get("/admin/identity/events", token).getBody().get("items");
        assertThat(dead).hasSize(1);
        assertThat(dead.at("/0/lastError").asText()).isEqualTo("not today");
        assertThat(dead.at("/0/attempts").asInt()).isEqualTo(20);
        assertThat(get("/admin/identity/status", token).text("undeliveredEvents.0.dead")).isEqualTo("1");

        String retry = "/admin/identity/events/" + dead.at("/0/id").asLong() + "/retry";
        assertThat(post(retry, token, REASON).text("status")).isEqualTo("PENDING");
        assertThat(post(retry, token, REASON).errorCode()).isEqualTo("EVENT_NOT_FOUND");
        relay();
        assertThat(receiver.arrived).last().isEqualTo("A:1");
        assertThat(get("/admin/identity/audit?targetType=EVENT", token).text("items.0.action")).isEqualTo("EVENT_RETRY");
    }

    @Test
    void ifTheReceiverIsDownNothingIsLostOrCounted() {
        receiver.httpStatus = 500;
        event(1, "A");
        relay();
        assertThat(job()).startsWith("FAILED: player doesn't take events");
        receiver.httpStatus = 200;
        relay();
        assertThat(receiver.arrived).as("pause of 5 seconds").isEmpty();
        clock.goForward(Duration.ofSeconds(5));
        relay();
        assertThat(receiver.arrived).containsExactly("A:1");
        assertThat(db.queryForObject("SELECT attempts FROM outbox", Integer.class)).isZero();
        assertThat(job()).isEqualTo("1 sent, 0 refused");
    }

    @Test
    void manyEventsGoInOneRun() {
        for (int i = 0; i < 450; i++) {
            event(i % 7, "E" + i);
        }
        relay();
        assertThat(count("SENT")).isEqualTo(450);
        assertThat(receiver.arrived.get(0)).isEqualTo("E0:0");
        assertThat(receiver.arrived.get(449)).isEqualTo("E449:" + 449 % 7);
    }

    /** One slow receiver or job must not stop the others. Spring Boot goes back to one thread very easily. */
    @Test
    void jobsHaveSeveralThreads() {
        assertThat(scheduler.getScheduledThreadPoolExecutor().getCorePoolSize()).isEqualTo(4);
        assertThat(scheduler.getThreadNamePrefix()).isEqualTo("scheduling-");
    }

    private void relay() {
        assertThat(relays).hasSize(1);
        relays.get(0).run();
    }

    private void event(long account, String type) {
        db.update("INSERT INTO outbox (event_id, destination, type, aggregate_id, payload, created_at) VALUES (?, 'player', ?, ?, '{}', NOW(3))",
                TimeUuid.toBytes(TimeUuid.create(clock.instant())), type, account);
    }

    private List<String> payloads(User user) {
        return db.queryForList("SELECT payload FROM outbox WHERE aggregate_id = ? ORDER BY id", String.class, user.getId());
    }

    private int count(String status) {
        return db.queryForObject("SELECT COUNT(*) FROM outbox WHERE status = ?", Integer.class, status);
    }

    private String job() {
        return db.queryForObject("SELECT last_result FROM job_lock WHERE name = 'outbox:player'", String.class);
    }
}
