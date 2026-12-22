package io.tanio.lobby.game.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** One tank per account across nodes (D115, D131): sessions of the nodes and the tickets of the lobby. */
class InGameDirectoryTest {

    private static final Instant T0 = Instant.parse("2026-12-22T12:00:00Z");
    private final InGameDirectory directory = new InGameDirectory();

    @Test
    void aTicketUntilTheNodeListsTheAccount() {
        directory.ticketSigned(5, 1, "1-1", "FFA", T0);
        assertThat(place(5, T0).isTicket()).isTrue();
        assertThat(directory.inGame()).as("a ticket isn't a player in a game").isEmpty();

        directory.nodeSessions(1, sessions(new Session(5, "1-1", "FFA", true)), T0.plusSeconds(2));
        Place p = place(5, T0.plusSeconds(2));
        assertThat(p.isTicket()).isFalse();
        assertThat(p.isConnected()).isTrue();
        assertThat(p.getSince()).isEqualTo(T0.plusSeconds(2));
        directory.nodeSessions(1, sessions(new Session(5, "1-1", "FFA", false)), T0.plusSeconds(9));
        assertThat(place(5, T0.plusSeconds(9)).getSince()).as("the same room: the first time stays").isEqualTo(T0.plusSeconds(2));
        assertThat(directory.inGame()).hasSize(1);
    }

    @Test
    void anUnusedTicketEndsAfter40Seconds() {
        directory.ticketSigned(5, 1, "1-1", "FFA", T0);
        assertThat(directory.find(5, T0.plusSeconds(39))).isPresent();
        assertThat(directory.find(5, T0.plusSeconds(40))).isEmpty();
        directory.nodeSessions(1, sessions(), T0.plusSeconds(10));
        assertThat(directory.find(5, T0.plusSeconds(10))).as("a node that doesn't list it yet removes no ticket").isPresent();
    }

    @Test
    void anAccountTheNodeNoLongerListsLeft() {
        directory.nodeSessions(1, sessions(new Session(5, "1-1", "FFA", true), new Session(6, "1-1", "FFA", true)), T0);
        directory.nodeSessions(2, sessions(), T0);
        assertThat(directory.inGame()).hasSize(2);
        directory.nodeSessions(1, sessions(new Session(6, "1-1", "FFA", true)), T0.plusSeconds(1));
        assertThat(directory.find(5, T0.plusSeconds(1))).isEmpty();
        assertThat(directory.find(6, T0.plusSeconds(1))).isPresent();
    }

    @Test
    void onTwoNodesTheConnectedTankWinsAndTheOtherIsToBeKicked() {
        assertThat(directory.nodeSessions(1, sessions(new Session(5, "1-1", "FFA", false)), T0)).isEmpty();
        assertThat(directory.nodeSessions(2, sessions(new Session(5, "2-3", "FFA", true)), T0)).isEmpty();
        assertThat(place(5, T0).getNode()).isEqualTo(2);
        assertThat(directory.nodeSessions(1, sessions(new Session(5, "1-1", "FFA", false)), T0.plusSeconds(1)))
                .as("the waiting old tank doesn't win back; it is a second tank").containsExactly(5L);
        assertThat(place(5, T0.plusSeconds(1)).getNode()).isEqualTo(2);

        directory.nodeSessions(2, sessions(), T0.plusSeconds(2));
        assertThat(directory.find(5, T0.plusSeconds(2))).isEmpty();
        directory.nodeSessions(1, sessions(new Session(5, "1-1", "FFA", false)), T0.plusSeconds(3));
        assertThat(place(5, T0.plusSeconds(3)).getRoomId()).as("the next poll finds the old tank again").isEqualTo("1-1");
    }

    @Test
    void bothConnectedTheTankKnownFirstWins() {
        directory.nodeSessions(1, sessions(new Session(5, "1-1", "FFA", true)), T0);
        assertThat(directory.nodeSessions(2, sessions(new Session(5, "2-3", "FFA", true)), T0)).containsExactly(5L);
        assertThat(place(5, T0).getNode()).isEqualTo(1);
    }

    @Test
    void aFreshTicketToAnotherNodeWins() {
        directory.nodeSessions(1, sessions(new Session(5, "1-1", "FFA", true)), T0);
        directory.ticketSigned(5, 2, "2-1", "FFA", T0.plusSeconds(1));
        assertThat(directory.nodeSessions(1, sessions(new Session(5, "1-1", "FFA", true)), T0.plusSeconds(2)))
                .as("its tank on node 1 is to be kicked").containsExactly(5L);
        assertThat(place(5, T0.plusSeconds(2)).getNode()).as("on the way to node 2").isEqualTo(2);
        assertThat(directory.nodeSessions(1, sessions(new Session(5, "1-1", "FFA", true)), T0.plusSeconds(41))).isEmpty();
        assertThat(place(5, T0.plusSeconds(41)).getNode()).as("the ticket wasn't used").isEqualTo(1);
    }

    @Test
    void aTicketToTheOwnRoomKeepsThePlace() {
        directory.nodeSessions(1, sessions(new Session(5, "1-1", "FFA", false)), T0);
        directory.ticketSigned(5, 1, "1-1", "FFA", T0.plusSeconds(5));
        Place p = place(5, T0.plusSeconds(5));
        assertThat(p.isTicket()).isFalse();
        assertThat(p.getSince()).isEqualTo(T0);
        assertThat(p.getTicketAt()).isEqualTo(T0.plusSeconds(5));
    }

    @Test
    void whenTheTankLeavesTheTicketForItsRoomKeepsTheAccountThere() {
        directory.nodeSessions(1, sessions(new Session(5, "1-1", "FFA", false), new Session(6, "1-1", "FFA", true)), T0);
        directory.ticketSigned(5, 1, "1-1", "FFA", T0.plusSeconds(5));

        directory.nodeSessions(1, sessions(), T0.plusSeconds(10));

        Place p = place(5, T0.plusSeconds(10));
        assertThat(p.isTicket()).as("the ticket of 5 s ago may still be used").isTrue();
        assertThat(p.getRoomId()).isEqualTo("1-1");
        assertThat(directory.find(5, T0.plusSeconds(45))).isEmpty();
        assertThat(directory.find(6, T0.plusSeconds(10))).as("no ticket: gone").isEmpty();
    }

    @Test
    void aTicketThatWasUsedStaysWithTheTank() {
        directory.ticketSigned(5, 1, "1-1", "FFA", T0);
        directory.nodeSessions(1, sessions(new Session(5, "1-1", "FFA", true)), T0.plusSeconds(2));
        assertThat(place(5, T0.plusSeconds(2)).getTicketAt()).isEqualTo(T0);
        directory.nodeSessions(1, sessions(), T0.plusSeconds(50));
        assertThat(directory.find(5, T0.plusSeconds(50))).isEmpty();
    }

    @Test
    void aNodeThatIsDownTakesItsPlayersAndTicketsAlong() {
        directory.nodeSessions(1, sessions(new Session(5, "1-1", "FFA", true)), T0);
        directory.ticketSigned(6, 1, "1-2", "FFA", T0);
        directory.ticketSigned(7, 2, "2-1", "FFA", T0);
        directory.nodeDown(1);
        assertThat(directory.find(5, T0)).isEmpty();
        assertThat(directory.find(6, T0)).isEmpty();
        assertThat(directory.find(7, T0)).isPresent();
    }

    private Place place(long account, Instant now) {
        Optional<Place> found = directory.find(account, now);
        assertThat(found).as("account " + account).isPresent();
        return found.get();
    }

    private static List<Session> sessions(Session... sessions) {
        return sessions.length == 0 ? Collections.emptyList() : Arrays.asList(sessions);
    }
}
