package io.tanio.lobby.live.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.lobby.game.application.Place;
import io.tanio.lobby.social.application.CardService;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Presence in memory (lobby.md §7): who sees what, when it's pushed, and the 10 s after a closed socket. */
class PresenceBookTest {

    private static final long WATCHER = 1;
    private static final long PLAYER = 2;
    private static final long STRANGER = 3;
    private static final Instant T0 = Instant.parse("2026-12-22T12:00:00Z");

    private final ObjectMapper json = new ObjectMapper();
    private final Sockets sockets = new Sockets(json);
    private final List<Long> wentOffline = new ArrayList<>();
    private final CardService cards = new CardService(null, null) {
        @Override
        public void wentOffline(Collection<Long> accountIds, Instant at) {
            wentOffline.addAll(accountIds);
        }
    };
    private final PartyBook parties = new PartyBook();
    private final PresenceBook book = new PresenceBook(new LiveSettings(), sockets, cards, parties);
    private final FakeConnection watcher = connect(WATCHER, Collections.singletonList(PLAYER), T0);

    @Test
    void aFriendSeesOnlineThenInGameThenOfflineAfterTenSeconds() throws IOException {
        FakeConnection player = connect(PLAYER, Collections.singletonList(WATCHER), T0);
        assertThat(watcher.presence()).containsExactly("2:ONLINE");

        book.tick(Collections.singletonList(place(PLAYER)), T0.plusSeconds(1));
        assertThat(watcher.presence()).as("friends see the room (D22)").containsExactly("2:IN_GAME:FFA:1-3");

        close(player, T0.plusSeconds(2));
        book.tick(Collections.emptyList(), T0.plusSeconds(2));
        assertThat(watcher.presence()).as("the tank left; the socket closed less than 10 s ago").containsExactly("2:ONLINE");
        book.tick(Collections.emptyList(), T0.plusSeconds(11));
        assertThat(watcher.presence()).isEmpty();
        book.tick(Collections.emptyList(), T0.plusSeconds(12));
        assertThat(watcher.presence()).containsExactly("2:OFFLINE");
        assertThat(wentOffline).containsExactly(PLAYER);
        assertThat(book.size()).as("the player is forgotten, the watcher stays").isEqualTo(1);
    }

    @Test
    void partyMembersWhoArentFriendsSeeEachOther() throws IOException {
        long stranger = 9;
        FakeConnection other = connect(stranger, Collections.emptyList(), T0);
        long invite = parties.invite(WATCHER, stranger, account -> false, T0).id;
        parties.accept(stranger, invite, account -> true, account -> false, T0);
        watcher.presence();

        connect(PLAYER, Collections.singletonList(WATCHER), T0);
        assertThat(other.presence()).as("not a friend, not in the party").isEmpty();
        book.tick(Collections.singletonList(place(WATCHER)), T0.plusSeconds(1));
        assertThat(other.presence()).as("a member of the party").containsExactly(WATCHER + ":IN_GAME:FFA:1-3");
    }

    @Test
    void theFirstChangeGoesAtOnceTheNextOneAfterASecond() throws IOException {
        connect(PLAYER, Collections.singletonList(WATCHER), T0);
        assertThat(watcher.presence()).containsExactly("2:ONLINE");
        book.setAway(PLAYER, true, T0.plusMillis(300));
        book.setAway(PLAYER, false, T0.plusMillis(500));
        book.setAway(PLAYER, true, T0.plusMillis(700));
        assertThat(watcher.presence()).isEmpty();
        book.tick(Collections.emptyList(), T0.plusSeconds(1));
        assertThat(watcher.presence()).as("only the newest status").containsExactly("2:AWAY");
    }

    @Test
    void aNewSocketWithinTenSecondsChangesNothingForTheFriends() throws IOException {
        FakeConnection player = connect(PLAYER, Collections.singletonList(WATCHER), T0);
        watcher.presence();
        close(player, T0.plusSeconds(5));
        book.tick(Collections.emptyList(), T0.plusSeconds(6));
        connect(PLAYER, Collections.singletonList(WATCHER), T0.plusSeconds(9));
        book.tick(Collections.emptyList(), T0.plusSeconds(20));
        assertThat(watcher.presence()).isEmpty();
        assertThat(wentOffline).isEmpty();
    }

    @Test
    void onlyFriendsSeeIt() throws IOException {
        FakeConnection stranger = connect(STRANGER, Collections.<Long>emptyList(), T0);
        connect(PLAYER, Collections.singletonList(WATCHER), T0);
        assertThat(stranger.presence()).isEmpty();

        book.friendsMade(STRANGER, PLAYER);
        book.setAway(PLAYER, true, T0.plusSeconds(2));
        assertThat(stranger.presence()).containsExactly("2:AWAY");
        watcher.presence();

        book.friendsParted(WATCHER, PLAYER);
        book.setAway(PLAYER, false, T0.plusSeconds(4));
        assertThat(watcher.presence()).isEmpty();
        assertThat(stranger.presence()).containsExactly("2:ONLINE");
    }

    @Test
    void aPlayerInAGameWithoutASocketIsSeenToo() throws IOException {
        book.tick(Collections.singletonList(place(PLAYER)), T0);
        assertThat(watcher.presence()).containsExactly("2:IN_GAME:FFA:1-3");
        book.tick(Collections.emptyList(), T0.plusSeconds(1));
        assertThat(watcher.presence()).containsExactly("2:OFFLINE");
        assertThat(wentOffline).containsExactly(PLAYER);
        assertThat(book.of(PLAYER, T0.plusSeconds(1)).getStatus()).isEqualTo(PresenceInfo.OFFLINE);
    }

    @Test
    void theLateCloseOfAReplacedSocketChangesNothing() throws IOException {
        FakeConnection first = connect(PLAYER, Collections.singletonList(WATCHER), T0);
        connect(PLAYER, Collections.singletonList(WATCHER), T0.plusSeconds(1));
        close(first, T0.plusSeconds(2)); // 4409 reaches the old socket after the new one is registered
        book.tick(Collections.emptyList(), T0.plusSeconds(20));
        assertThat(watcher.presence()).containsExactly("2:ONLINE");
        book.setAway(PLAYER, true, T0.plusSeconds(21));
        assertThat(watcher.presence()).as("the new socket still counts").containsExactly("2:AWAY");
    }

    @Test
    void aSocketThatClosesDuringItsConnectIsNeverRegistered() throws IOException {
        LiveSocket socket = add(PLAYER, "late", T0);
        book.opening(PLAYER, "late");
        sockets.remove(socket);
        book.socketClosed(PLAYER, "late", T0.plusMillis(10)); // its close handler runs while the connect reads the friends
        book.socketOpened(PLAYER, "late", Collections.singletonList(WATCHER), T0.plusMillis(20));
        book.tick(Collections.emptyList(), T0.plusSeconds(20));
        assertThat(watcher.presence()).isEmpty();
        assertThat(book.size()).as("only the watcher").isEqualTo(1);
        assertThat(book.linkSizes()).containsExactly(1, 1, 0);
    }

    @Test
    void friendNewsDuringAConnectCounts() throws IOException {
        FakeConnection stranger = connect(STRANGER, Collections.<Long>emptyList(), T0);
        LiveSocket socket = add(PLAYER, "p", T0);
        book.opening(PLAYER, "p");
        book.friendsParted(WATCHER, PLAYER); // a block, committed after the connect read the friends
        book.friendsMade(PLAYER, STRANGER);
        book.socketOpened(PLAYER, "p", Collections.singletonList(WATCHER), T0);
        sockets.hello(socket, Collections.emptyMap());
        FakeConnection player = (FakeConnection) socket.getConnection();
        assertThat(watcher.presence()).as("the blocked one sees nothing").isEmpty();
        assertThat(stranger.presence()).containsExactly("2:ONLINE");

        book.setAway(WATCHER, true, T0.plusSeconds(2));
        book.setAway(STRANGER, true, T0.plusSeconds(2));
        assertThat(player.presence()).containsExactly("3:AWAY");
    }

    @Test
    void nothingIsLeftWhenEverybodyHasGone() {
        FakeConnection player = connect(PLAYER, Collections.singletonList(WATCHER), T0);
        FakeConnection stranger = connect(STRANGER, Collections.singletonList(PLAYER), T0);
        book.friendsMade(PLAYER, STRANGER);
        close(player, T0.plusSeconds(1));
        close(stranger, T0.plusSeconds(1));
        close(watcher, T0.plusSeconds(1));
        book.tick(Collections.emptyList(), T0.plusSeconds(12));
        assertThat(book.size()).isZero();
        assertThat(book.linkSizes()).containsExactly(0, 0, 0);
    }

    /** As SocketService does: register, read the friends, hello. */
    private FakeConnection connect(long accountId, List<Long> friends, Instant at) {
        String id = "c" + accountId + "-" + at.toEpochMilli();
        LiveSocket socket = add(accountId, id, at);
        book.opening(accountId, id);
        book.socketOpened(accountId, id, friends, at);
        sockets.hello(socket, Collections.emptyMap());
        return (FakeConnection) socket.getConnection();
    }

    private LiveSocket add(long accountId, String id, Instant at) {
        FakeConnection connection = new FakeConnection(id, accountId);
        LiveSocket socket = new LiveSocket(connection, new Login(accountId, "s", at.plusSeconds(1800)), "127.0.0.1", "1.0", 1, at, 1);
        connection.socket = socket;
        sockets.add(socket);
        return socket;
    }

    /** As SocketService does: forget the socket, then tell the book. */
    private void close(FakeConnection connection, Instant at) {
        sockets.remove(connection.socket);
        book.socketClosed(connection.accountId, connection.id, at);
    }

    private static Place place(long accountId) {
        return new Place(accountId, 1, "1-3", "FFA", false, true, T0, null);
    }

    /** Collects the frames a socket got. */
    private final class FakeConnection implements Connection {

        private final String id;
        private final long accountId;
        private final List<String> frames = new ArrayList<>();
        private LiveSocket socket;

        FakeConnection(String id, long accountId) {
            this.id = id;
            this.accountId = accountId;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public synchronized boolean send(String text) {
            frames.add(text);
            return true;
        }

        @Override
        public void close(int code, String reason) {
            frames.add("closed " + code);
        }

        /** The presence pushes since the last call, as account:status[:mode:room]. */
        synchronized List<String> presence() throws IOException {
            List<String> result = new ArrayList<>();
            for (String frame : frames) {
                JsonNode node = json.readTree(frame);
                if (node.path("t").asText().equals("presence")) {
                    JsonNode d = node.get("d");
                    List<String> parts = new ArrayList<>(Arrays.asList(d.get("accountId").asText(), d.get("status").asText()));
                    if (d.has("mode")) {
                        parts.add(d.get("mode").asText());
                        parts.add(d.get("roomId").asText());
                    }
                    result.add(String.join(":", parts));
                }
            }
            List<String> keep = frames.stream().filter(f -> !f.contains("\"presence\"")).collect(Collectors.toList());
            frames.clear();
            frames.addAll(keep);
            return result;
        }
    }
}
