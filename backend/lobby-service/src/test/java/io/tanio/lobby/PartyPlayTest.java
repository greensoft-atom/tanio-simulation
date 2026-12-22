package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tanio.game.ticket.JoinTicket;
import io.tanio.game.ticket.TicketCodec;
import io.tanio.lobby.play.application.PartyNotReady;
import io.tanio.lobby.play.application.PlayAnswer;
import io.tanio.lobby.play.application.PlayService;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** party.play and joining a friend (lobby.md §10, D141): one room for the whole party, or nobody plays. */
class PartyPlayTest extends ApiTest {

    private final TicketCodec codec = new TicketCodec(TICKET_SECRET);

    @Autowired
    PlayService play;

    @Test
    void aPartyOfFourGetsOneRoomAndATicketEach() throws Exception {
        List<Long> party = Arrays.asList(newAccount(), newAccount(), newAccount(), newAccount());
        nodes.node(1).room("1-3", 15, 0, 31); // 15 + 4 is above the soft cap of 18
        nodes.node(2).room("2-3", 14, 0, 31);
        poll();

        Map<Long, PlayAnswer> answers = play.playParty(party, "FFA", versions(party, 1), () -> party);

        assertThat(answers.keySet()).containsExactlyElementsOf(party);
        assertThat(nodes.node(2).reservations).containsExactly("2-3:" + party.get(0) + "," + party.get(1) + "," + party.get(2) + ","
                + party.get(3));
        for (Long member : party) {
            JoinTicket ticket = codec.read(answers.get(member).getTicket(), clock.instant());
            assertThat(ticket.getAccountId()).isEqualTo(member);
            assertThat(ticket.getRoomId()).isEqualTo("2-3");
        }
        assertThat(nodes.node(1).reservations).isEmpty();
    }

    @Test
    void nobodyPlaysWhenOneMemberIsNotReady() throws Exception {
        List<Long> party = Arrays.asList(newAccount(), newAccount(), newAccount(), newAccount());
        nodes.node(1).room("1-5", 6, 0, 31);
        nodes.node(1).session(party.get(1), "1-5", true);
        poll();
        Map<Long, Integer> versions = versions(party, 1);
        versions.put(party.get(2), 2);
        versions.remove(party.get(3)); // no socket

        assertThatThrownBy(() -> play.playParty(party, "FFA", versions, () -> party)).isInstanceOf(PartyNotReady.class)
                .extracting(e -> ((PartyNotReady) e).getAccountIds()).isEqualTo(party.subList(1, 4));
        assertThat(nodes.node(1).reservations).isEmpty();
        assertThat(nodes.node(2).reservations).isEmpty();

        clock.goForward(Duration.ofSeconds(2));
        List<Long> other = Arrays.asList(newAccount(), newAccount());
        profiles.banned.add(other.get(1));
        assertThatThrownBy(() -> play.playParty(other, "FFA", versions(other, 1), () -> other)).isInstanceOf(PartyNotReady.class)
                .extracting(e -> ((PartyNotReady) e).getAccountIds()).isEqualTo(other.subList(1, 2));
        assertThat(nodes.node(2).reservations).as("profiles come before the reservation").isEmpty();
        for (Long member : party.subList(1, 4)) {
            assertThat(post(member, "/play", "{'mode': 'FFA', 'gameDataVersion': 1}").errorCode()).as("the play lock is free again")
                    .isNotEqualTo("PLAY_TOO_OFTEN");
        }
    }

    @Test
    void nobodyGetsATicketWhenTheBanOrALeavingMemberComesAfterTheReservation() throws Exception {
        nodes.node(1).room("1-7", 2, 0, 31);
        poll();
        List<Long> party = Arrays.asList(newAccount(), newAccount(), newAccount());
        int[] calls = {0};
        assertThatThrownBy(() -> play.playParty(party, "FFA", versions(party, 1), () -> {
            if (++calls[0] == 2) { // after the reservation: the ban arrives
                gameNodes.block(party.get(2), "BANNED");
            }
            return party;
        })).isInstanceOf(PartyNotReady.class).extracting(e -> ((PartyNotReady) e).getAccountIds()).isEqualTo(party.subList(2, 3));
        assertThat(nodes.node(1).reservations).hasSize(1);
        for (Long member : party) {
            assertThat(gameNodes.place(member)).as("no ticket for anybody").isEmpty();
        }

        clock.goForward(Duration.ofSeconds(2));
        List<Long> next = Arrays.asList(newAccount(), newAccount(), newAccount());
        List<Long> afterOneLeft = next.subList(0, 2);
        int[] checks = {0};
        assertThatThrownBy(() -> play.playParty(next, "FFA", versions(next, 1), () -> ++checks[0] == 1 ? next : afterOneLeft))
                .isInstanceOf(PartyNotReady.class).extracting(e -> ((PartyNotReady) e).getAccountIds()).isEqualTo(next.subList(2, 3));
        for (Long member : next) {
            assertThat(gameNodes.place(member)).isEmpty();
        }
        assertThat(post(next.get(1), "/play", "{'mode': 'FFA', 'gameDataVersion': 1}").getStatus()).isEqualTo(200);
    }

    @Test
    void joiningAFriendTakesASeatInItsRoomAboveTheSoftCap() throws Exception {
        long me = player();
        long friend = player();
        post(me, "/social/friend-requests", "{'accountId': " + friend + "}");
        post(friend, "/social/friend-requests", "{'accountId': " + me + "}");
        nodes.node(1).room("1-5", 3, 0, 31);
        nodes.node(1).session(me, "1-5", true); // my own tank elsewhere is given up
        nodes.node(2).room("2-4", 19, 0, 31);
        nodes.node(2).session(friend, "2-4", true);
        poll();

        Answer joined = join(me, friend);
        assertThat(joined.getStatus()).as(joined.getBody().toString()).isEqualTo(200);
        assertThat(codec.read(joined.text("ticket"), clock.instant()).getRoomId()).isEqualTo("2-4");
        assertThat(nodes.node(2).reservations).containsExactly("2-4:" + me + " with " + friend);
        assertThat(nodes.node(1).kicks).containsExactly(me + ":DUPLICATE");

        clock.goForward(Duration.ofSeconds(2));
        nodes.node(2).refusals.add("FRIEND_GONE");
        assertThat(join(me, friend).errorCode()).isEqualTo("PLAY_FRIEND_NOT_IN_GAME");
        clock.goForward(Duration.ofSeconds(2));
        nodes.node(2).refusals.add("ROOM_FULL");
        Answer full = join(me, friend);
        assertThat(full.getStatus()).isEqualTo(503);
        assertThat(full.errorCode()).isEqualTo("PLAY_FRIEND_ROOM_FULL");

        clock.goForward(Duration.ofSeconds(2));
        long stranger = player();
        assertThat(join(stranger, friend).errorCode()).as("not a friend").isEqualTo("PLAY_FRIEND_NOT_IN_GAME");
        assertThat(join(friend, me).errorCode()).as("I play no game now").isEqualTo("PLAY_FRIEND_NOT_IN_GAME");
        clock.goForward(Duration.ofSeconds(2));
        Answer other = post(me, "/play", "{'mode': 'FFA', 'gameDataVersion': 2, 'friendId': " + friend + "}");
        assertThat(other.errorCode()).isEqualTo("PLAY_GAME_DATA_MISMATCH");
    }

    @Test
    void joiningAFriendOnTheSameNodeGetsATicketAfterTheKick() throws Exception {
        long me = player();
        long friend = player();
        post(me, "/social/friend-requests", "{'accountId': " + friend + "}");
        post(friend, "/social/friend-requests", "{'accountId': " + me + "}");
        nodes.node(1).room("1-5", 3, 0, 31);
        nodes.node(1).room("1-6", 5, 0, 31);
        nodes.node(1).session(me, "1-5", true);
        nodes.node(1).session(friend, "1-6", true);
        poll();

        Answer joined = join(me, friend);
        assertThat(joined.getStatus()).as(joined.getBody().toString()).isEqualTo(200);
        JoinTicket ticket = codec.read(joined.text("ticket"), clock.instant().plusSeconds(1));
        assertThat(nodes.node(1).kicks).containsExactly(me + ":DUPLICATE");
        assertThat(ticket.getIssuedAt()).as("the node refuses tickets of the kick's second (D132)")
                .isAfter(clock.instant().truncatedTo(ChronoUnit.SECONDS));
        assertThat(nodes.node(1).reservations).containsExactly("1-6:" + me + " with " + friend);
    }

    @Test
    void aPlayerKeepsItsTankWhenTheFriendsRoomCantTakeIt() throws Exception {
        long me = player();
        long friend = player();
        post(me, "/social/friend-requests", "{'accountId': " + friend + "}");
        post(friend, "/social/friend-requests", "{'accountId': " + me + "}");
        nodes.node(1).room("1-5", 3, 0, 31);
        nodes.node(1).session(me, "1-5", true);
        nodes.node(2).room("2-4", 20, 0, 31);
        nodes.node(2).session(friend, "2-4", true);
        poll();

        nodes.node(2).refusals.add("ROOM_FULL");
        assertThat(join(me, friend).errorCode()).isEqualTo("PLAY_FRIEND_ROOM_FULL");
        clock.goForward(Duration.ofSeconds(2));
        nodes.node(2).refusals.add("NODE_DRAINING");
        assertThat(join(me, friend).errorCode()).isEqualTo("PLAY_FRIEND_ROOM_FULL");
        assertThat(nodes.node(1).kicks).as("the own tank plays on").isEmpty();
    }

    private Answer join(long account, long friend) throws Exception {
        return post(account, "/play", "{'mode': 'FFA', 'gameDataVersion': 1, 'friendId': " + friend + "}");
    }

    private static Map<Long, Integer> versions(List<Long> party, int version) {
        Map<Long, Integer> versions = new HashMap<>();
        party.forEach(member -> versions.put(member, version));
        return versions;
    }
}
