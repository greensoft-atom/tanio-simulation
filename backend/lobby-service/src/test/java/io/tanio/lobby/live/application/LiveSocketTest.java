package io.tanio.lobby.live.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The order of the frames of one socket (nothing overtakes hello), a slow phone, and the newest token (lobby.md §2). */
class LiveSocketTest {

    private static final Instant T0 = Instant.parse("2026-12-22T12:00:00Z");

    private final List<String> sent = new ArrayList<>();
    private boolean keepsUp = true;
    private final Connection connection = new Connection() {
        @Override
        public String id() {
            return "c1";
        }

        @Override
        public boolean send(String text) {
            sent.add(text);
            return keepsUp;
        }

        @Override
        public void close(int code, String reason) {
            sent.add("closed " + code + " " + reason);
        }
    };
    private final LiveSocket socket = new LiveSocket(connection, new Login(7, "s", T0.plusSeconds(1800)), "127.0.0.1", "1.0", 1, T0, 1);

    @Test
    void framesBeforeHelloWaitForIt() {
        socket.send("push 1");
        socket.send("push 2");
        assertThat(sent).isEmpty();
        socket.sendFirst("hello");
        socket.send("push 3");
        assertThat(sent).containsExactly("hello", "push 1", "push 2", "push 3");
    }

    @Test
    void aPhoneThatDoesNotTakeItsDataIsClosedWith1008() {
        socket.sendFirst("hello");
        keepsUp = false;
        socket.send("push");
        assertThat(sent).containsExactly("hello", "push", "closed 1008 SLOW");
        assertThat(socket.getClosedBy()).as("stored in presence_session").isEqualTo(CloseCode.SLOW);
    }

    @Test
    void anOlderTokenThatArrivesLateChangesNothing() {
        socket.renewed(T0.plusSeconds(3600));
        socket.renewed(T0.plusSeconds(2400));
        assertThat(socket.getTokenExpiresAt()).isEqualTo(T0.plusSeconds(3600));
    }
}
