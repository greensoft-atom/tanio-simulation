package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.test.Answer;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** Events of identity: a banned or deleted account leaves its game at once, and gets no new ticket (D132). */
class EventsTest extends ApiTest {

    @Test
    void aBannedPlayerIsKickedOnEveryNode() throws Exception {
        nodes.node(1).room("1-1", 1, 0, 20);
        nodes.node(1).session(701, "1-1", true);
        poll();
        assertThat(events(status(701, "BANNED")).getBody().get("done")).hasSize(1);
        assertThat(nodes.node(1).kicks).containsExactly("701:BANNED");
        assertThat(nodes.node(2).kicks).containsExactly("701:BANNED");

        events(status(702, "DELETED"));
        assertThat(nodes.node(1).kicks).endsWith("702:ADMIN");
        events(status(701, "ACTIVE"));
        assertThat(nodes.node(1).kicks).as("the end of a ban kicks nobody").hasSize(2);
    }

    @Test
    void aBannedAccountGetsNoTicketAndThePollsKickItWhereverItShowsUp() throws Exception {
        nodes.node(2).down = true; // still counted as up: one failure isn't enough
        String ban = status(703, "BANNED");
        assertThat(events(ban).getBody().get("done")).as("a node that doesn't answer fails nothing").hasSize(1);
        assertThat(events(ban).getBody().get("done")).as("the same event again").hasSize(1);
        assertThat(nodes.node(1).kicks).containsExactly("703:BANNED");

        Answer play = play(703);
        assertThat(play.getStatus()).isEqualTo(403);
        assertThat(play.errorCode()).isEqualTo("AUTH_BANNED");
        assertThat(profiles.asked).as("player-service may not know the ban yet").doesNotContain(703L);

        nodes.node(2).down = false;
        nodes.node(2).session(703, "2-1", true); // a ticket signed just before the ban
        poll();
        assertThat(nodes.node(2).kicks).containsExactly("703:BANNED");

        events(status(703, "ACTIVE"));
        clock.goForward(Duration.ofSeconds(2));
        assertThat(play(703).getStatus()).as("the ban ended").isEqualTo(200);
    }
}
