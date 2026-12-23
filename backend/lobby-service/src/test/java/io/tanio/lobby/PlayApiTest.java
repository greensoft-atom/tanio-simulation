package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import io.tanio.game.data.Stat;
import io.tanio.game.ticket.JoinTicket;
import io.tanio.game.ticket.TicketCodec;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** POST /api/v1/play (lobby.md §4.1, D131, D132). */
class PlayApiTest extends ApiTest {

    private final TicketCodec codec = new TicketCodec(TICKET_SECRET);

    @Test
    void aPlayerGetsANewRoomAndATicketForIt() throws Exception {
        long account = newAccount();
        Answer answer = play(account);

        assertThat(answer.getStatus()).as(answer.getBody().toString()).isEqualTo(200);
        assertThat(answer.text("mode")).isEqualTo("FFA");
        assertThat(answer.text("wsPath")).isEqualTo("/ws/game/1");
        assertThat(nodes.node(1).reservations).containsExactly("new:" + account);
        JoinTicket ticket = codec.read(answer.text("ticket"), clock.instant());
        assertThat(ticket.getAccountId()).isEqualTo(account);
        assertThat(ticket.getNode()).isEqualTo(1);
        assertThat(ticket.getRoomId()).isEqualTo("1-101");
        assertThat(ticket.getNickname()).isEqualTo("Hero" + account);
        assertThat(ticket.getTag()).isEqualTo(1234);
        assertThat(ticket.getLevel()).isEqualTo(31);
        assertThat(ticket.getVipLevel()).isEqualTo(1);
        assertThat(ticket.getStars()).isEqualTo(2);
        assertThat(ticket.getBonusPct().get(Stat.MAX_HEALTH)).isEqualTo(6.0);
        assertThat(ticket.getBonusPct().get(Stat.RELOAD)).isEqualTo(4.0);
        assertThat(ticket.getClassMask()).as("SimpleCanon, DoubleCanon, TripleCanon; an unknown class is left out").isEqualTo(0b111);
        assertThat(ticket.getLook().getSkin()).isEqualTo("SKIN_Tiger");
        assertThat(Duration.between(ticket.getIssuedAt(), ticket.getExpiresAt())).isEqualTo(JoinTicket.LIFETIME);
        assertThat(Instant.parse(answer.text("expiresAt"))).isEqualTo(ticket.getExpiresAt());
        assertThat(ticket.getItems()).as("a player-service before step 3d sends no equipment").isEmpty();
    }

    @Test
    void theTicketCarriesTheEquipmentUpToThePerMatchLimit() throws Exception {
        long account = newAccount();
        Map<String, Integer> owned = new LinkedHashMap<>();
        owned.put("MINE", 9);
        owned.put("SCOPE", 1);
        owned.put("LEVEL_UP", 0);
        owned.put("ROCKET", 4);
        profiles.equipment.put(account, owned);

        JoinTicket ticket = codec.read(play(account).text("ticket"), clock.instant());
        assertThat(ticket.getItems()).as("5 mines per match; no use left and a code of newer game data are left out")
                .containsOnly(entry("MINE", 5), entry("SCOPE", 1));
    }

    @Test
    void oneCallEvery2Seconds() throws Exception {
        long account = newAccount();
        assertThat(play(account).getStatus()).isEqualTo(200);
        assertThat(play(account).errorCode()).isEqualTo("PLAY_TOO_OFTEN");
        assertThat(play(account).getStatus()).isEqualTo(429);
        clock.goForward(Duration.ofSeconds(2));
        assertThat(play(account).getStatus()).isEqualTo(200);
    }

    @Test
    void wrongRequestsAreRefused() throws Exception {
        assertThat(play(newAccount(), "NO_MODE", 1).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(play(newAccount(), "FFA", 0).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(post(newAccount(), "/play", "{'gameDataVersion': 1}").errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void aSecondCallGoesToTheSameRoomAsTheTicketAndThenAsTheTank() throws Exception {
        long account = newAccount();
        nodes.node(2).room("2-7", 5, 0, 30);
        poll();
        String room = roomOf(play(account));
        assertThat(room).isEqualTo("2-7");

        clock.goForward(Duration.ofSeconds(3));
        assertThat(roomOf(play(account))).as("the ticket of 3 s ago").isEqualTo("2-7");
        assertThat(nodes.node(2).reservations).containsExactly("2-7:" + account, "2-7:" + account);

        nodes.node(2).session(account, "2-7", false); // it joined, then lost the connection
        clock.goForward(Duration.ofSeconds(60));
        poll();
        assertThat(roomOf(play(account))).as("its tank waits there").isEqualTo("2-7");

        nodes.node(2).sessions.clear(); // the tank's time is over, but the ticket of just now is valid
        poll();
        clock.goForward(Duration.ofSeconds(3));
        assertThat(roomOf(play(account))).as("still the ticket's room, not a second one elsewhere").isEqualTo("2-7");
        assertThat(nodes.node(1).reservations).isEmpty();
    }

    @Test
    void whenTheOwnRoomCantTakeThePlayerTheOldPlaceIsKickedFirst() throws Exception {
        long account = newAccount();
        nodes.node(1).version = 2; // updated while the player was away; the client still has version 1
        nodes.node(1).room("1-5", 6, 0, 31);
        nodes.node(1).session(account, "1-5", false);
        poll();

        Answer answer = play(account);

        assertThat(answer.text("wsPath")).isEqualTo("/ws/game/2");
        assertThat(nodes.node(1).reservations).isEmpty();
        assertThat(nodes.node(1).kicks).containsExactly(account + ":DUPLICATE");
    }

    @Test
    void ifTheOldPlaceCantBeKickedThereIsNoSecondTicket() throws Exception {
        long account = newAccount();
        nodes.node(1).room("1-5", 6, 0, 31);
        nodes.node(1).session(account, "1-5", false);
        poll();
        nodes.node(1).down = true; // after the poll: the lobby still counts it as up

        Answer answer = play(account);

        assertThat(answer.getStatus()).isEqualTo(503);
        assertThat(answer.errorCode()).isEqualTo("PLAY_UNAVAILABLE");
        assertThat(nodes.node(2).reservations).isEmpty();
    }

    @Test
    void aSecondTankOnAnotherNodeIsKickedByThePoll() throws Exception {
        long account = newAccount();
        nodes.node(1).session(account, "1-5", false); // the old tank waits
        nodes.node(2).session(account, "2-1", true); // the player plays here
        poll();
        assertThat(nodes.node(2).kicks).as("node 2 has the connected tank").isEmpty();
        poll();
        assertThat(nodes.node(1).kicks).containsExactly(account + ":DUPLICATE");
        assertThat(gameNodes.place(account).get().getNode()).isEqualTo(2);
    }

    @Test
    void aBadProfileGivesNoTicket() throws Exception {
        long account = newAccount();
        profiles.broken.add(account);
        Answer answer = play(account);
        assertThat(answer.getStatus()).isEqualTo(503);
        assertThat(answer.errorCode()).isEqualTo("PLAY_UNAVAILABLE");
        assertThat(nodes.node(1).reservations).isEmpty();
        assertThat(nodes.node(2).reservations).isEmpty();
    }

    @Test
    void aNodeThatAnswersWithAnotherIdIsDown() throws Exception {
        nodes.node(1).answersAs = 3; // a wrong address in tanio.game.nodes
        for (int i = 0; i < 3; i++) {
            poll();
        }
        assertThat(gameNodes.node(1).get().isUp()).isFalse();
        assertThat(play(newAccount()).text("wsPath")).isEqualTo("/ws/game/2");

        nodes.node(1).answersAs = null;
        poll();
        assertThat(gameNodes.node(1).get().isUp()).isTrue();
    }

    @Test
    void aTankOnAnotherNodeWinsOverTheBestRoom() throws Exception {
        long account = newAccount();
        nodes.node(1).room("1-3", 10, 0, 31);
        nodes.node(2).room("2-9", 2, 0, 31);
        nodes.node(2).session(account, "2-9", true);
        poll();
        Answer answer = play(account);
        assertThat(answer.text("wsPath")).isEqualTo("/ws/game/2");
        assertThat(roomOf(answer)).isEqualTo("2-9");
    }

    @Test
    void whenTheOwnRoomIsGoneANewRoomIsChosen() throws Exception {
        long account = newAccount();
        nodes.node(1).room("1-3", 4, 0, 31);
        nodes.node(1).room("1-4", 18, 0, 31);
        poll();
        assertThat(roomOf(play(account))).isEqualTo("1-3");

        nodes.node(1).rooms.removeIf(r -> r.getId().equals("1-3")); // the room closed before the player came
        nodes.node(1).refusals.add("ROOM_GONE");
        poll();
        clock.goForward(Duration.ofSeconds(3));
        String room = roomOf(play(account));
        assertThat(room).isNotEqualTo("1-3");
        assertThat(nodes.node(1).reservations.get(1)).isEqualTo("1-3:" + account);
        assertThat(nodes.node(1).kicks).as("its old ticket is void").containsExactly(account + ":DUPLICATE");
        assertThat(nodes.node(2).reservations).as("a new room on the emptier node").containsExactly("new:" + account);
    }

    @Test
    void roomsWithFewHumansAreFilledFirstTheFullestFirst() throws Exception {
        nodes.node(1).room("1-1", 3, 0, 10);
        nodes.node(1).room("1-2", 9, 2, 80);
        nodes.node(2).room("2-1", 11, 1, 31); // 12 with the held seat: not "few" any more
        nodes.node(2).room("2-2", 18, 0, 31); // at the soft cap
        poll();
        assertThat(roomOf(play(newAccount()))).isEqualTo("1-2");
    }

    @Test
    void theSeatsJustReservedCountBeforeTheNodeShowsThem() throws Exception {
        nodes.node(1).room("1-1", 17, 0, 31);
        poll();
        assertThat(roomOf(play(newAccount()))).isEqualTo("1-1");
        assertThat(roomOf(play(newAccount()))).as("1-1 has 18 now, the soft cap").isNotEqualTo("1-1");
    }

    @Test
    void aboveTwelveHumansTheNearestLevelWins() throws Exception {
        nodes.node(1).room("1-1", 14, 0, 10);
        nodes.node(1).room("1-2", 13, 0, 60);
        nodes.node(2).room("2-1", 15, 0, 35);
        poll();
        long account = newAccount();
        profiles.levels.put(account, 55);
        assertThat(roomOf(play(account))).isEqualTo("1-2");
    }

    @Test
    void aNewRoomGoesToTheNodeWithTheFewestPlayers() throws Exception {
        nodes.node(1).room("1-1", 18, 0, 31);
        nodes.node(2).room("2-1", 18, 0, 31);
        nodes.node(2).room("2-2", 18, 0, 31);
        nodes.node(1).room("1-2", 18, 0, 31);
        nodes.node(1).room("1-3", 18, 0, 31);
        poll();
        Answer answer = play(newAccount());
        assertThat(answer.text("wsPath")).isEqualTo("/ws/game/2");
        assertThat(nodes.node(2).reservations).hasSize(1).allMatch(r -> r.startsWith("new:"));
    }

    @Test
    void aRefusedRoomIsFollowedByTheNextAtMostThreeTimes() throws Exception {
        nodes.node(1).room("1-1", 10, 0, 31);
        nodes.node(1).room("1-2", 9, 0, 31);
        nodes.node(1).refusals.add("ROOM_FULL");
        poll();
        assertThat(roomOf(play(newAccount()))).isEqualTo("1-2");

        clock.goForward(Duration.ofSeconds(5));
        nodes.node(1).refusals.add("ROOM_FULL");
        nodes.node(1).refusals.add("ROOM_FULL");
        nodes.node(2).refusals.add("ROOM_BUSY");
        long account = newAccount();
        Answer answer = play(account);
        assertThat(answer.getStatus()).isEqualTo(503);
        assertThat(answer.errorCode()).isEqualTo("PLAY_NO_ROOM");
        assertThat(nodes.node(1).reservations).endsWith("1-1:" + account, "1-2:" + account);
        assertThat(nodes.node(2).reservations).containsExactly("new:" + account);
    }

    @Test
    void onlyNodesWithTheClientsGameDataVersion() throws Exception {
        nodes.node(1).version = 2;
        poll();
        assertThat(play(newAccount(), "FFA", 2).text("wsPath")).isEqualTo("/ws/game/1");
        assertThat(play(newAccount(), "FFA", 1).text("wsPath")).isEqualTo("/ws/game/2");
        Answer old = play(newAccount(), "FFA", 3);
        assertThat(old.getStatus()).isEqualTo(409);
        assertThat(old.errorCode()).isEqualTo("PLAY_GAME_DATA_MISMATCH");
    }

    @Test
    void drainingSlowAndUnfitNodesGetNoNewPlayers() throws Exception {
        nodes.node(1).state = "DRAINING";
        nodes.node(2).workerP99 = 45;
        poll();
        assertThat(play(newAccount()).errorCode()).isEqualTo("PLAY_NO_ROOM");

        nodes.node(2).workerP99 = 3;
        nodes.node(2).playable.clear();
        poll();
        assertThat(play(newAccount()).errorCode()).as("node 2 can't run FFA").isEqualTo("PLAY_NO_ROOM");
    }

    @Test
    void fullServersAnswerWithoutAskingPlayerService() throws Exception {
        nodes.node(1).maxRooms = 1;
        nodes.node(1).room("1-1", 18, 0, 31);
        nodes.node(2).maxRooms = 1;
        nodes.node(2).room("2-1", 17, 1, 31);
        poll();
        long account = newAccount();
        Answer answer = play(account);
        assertThat(answer.getStatus()).isEqualTo(503);
        assertThat(answer.errorCode()).isEqualTo("PLAY_NO_ROOM");
        assertThat(profiles.asked).as("no profile for a player who can't get a seat").doesNotContain(account);
        assertThat(nodes.node(1).reservations).as("no room may open there").isEmpty();
        assertThat(nodes.node(2).reservations).isEmpty();

        nodes.node(2).maxRooms = 2;
        poll();
        clock.goForward(Duration.ofSeconds(2));
        assertThat(roomOf(play(account))).as("node 2 may open a room again").isNotNull();
        assertThat(profiles.asked).contains(account);
    }

    @Test
    void withoutNodesThereIsNoRoom() throws Exception {
        nodes.node(1).down = true;
        nodes.node(2).down = true;
        for (int i = 0; i < 3; i++) {
            poll();
        }
        long account = newAccount();
        Answer answer = play(account);
        assertThat(answer.getStatus()).isEqualTo(503);
        assertThat(answer.errorCode()).isEqualTo("PLAY_NO_ROOM");
        clock.goForward(Duration.ofSeconds(2));
        assertThat(play(account).errorCode()).as("a failed call doesn't stay running").isEqualTo("PLAY_NO_ROOM");
    }

    @Test
    void aBannedPlayerGetsNoSeat() throws Exception {
        long account = newAccount();
        profiles.banned.add(account);
        Answer answer = play(account);
        assertThat(answer.getStatus()).isEqualTo(403);
        assertThat(answer.errorCode()).isEqualTo("AUTH_BANNED");
        assertThat(nodes.node(1).reservations).isEmpty();
        assertThat(nodes.node(2).reservations).isEmpty();

        profiles.down = true;
        assertThat(play(newAccount()).errorCode()).isEqualTo("PLAY_UNAVAILABLE");
    }

    @Test
    void aClosedModeTakesNoNewPlayersButLetsAPlayerBackToItsTank() throws Exception {
        long playing = newAccount();
        nodes.node(1).room("1-5", 6, 0, 31);
        nodes.node(1).session(playing, "1-5", false);
        poll();
        setting("mode.FFA.enabled", 0);

        Answer closed = play(newAccount());
        assertThat(closed.getStatus()).isEqualTo(409);
        assertThat(closed.errorCode()).isEqualTo("PLAY_MODE_CLOSED");
        assertThat(roomOf(play(playing))).isEqualTo("1-5");

        setting("mode.GUILD_WAR.enabled", 1);
        Answer guildWar = play(newAccount(), "GUILD_WAR", 1);
        assertThat(guildWar.errorCode()).as("only in guild matches (D174)").isEqualTo("PLAY_MODE_CLOSED");
    }

    @Test
    void aNodeThatIsDownLosesItsPlayersAfterThreeFailedPolls() throws Exception {
        long account = newAccount();
        nodes.node(1).room("1-5", 6, 0, 31);
        nodes.node(1).session(account, "1-5", true);
        poll();
        nodes.node(1).down = true;
        poll();
        poll();
        assertThat(gameNodes.place(account)).as("two failures: maybe only slow").isPresent();
        poll();
        assertThat(gameNodes.place(account)).isEmpty();
        assertThat(play(account).text("wsPath")).isEqualTo("/ws/game/2");
    }

    @Test
    void everyNodeGetsTheSwitchesWhenItShowsOthers() throws Exception {
        assertThat(nodes.node(1).switchesSent).as("the defaults of the node are the settings").isEmpty();
        setting("bots.fill-to", 30);
        setting("bots.enabled", 0);
        poll();
        assertThat(nodes.node(1).switchesSent).hasSize(1);
        assertThat(nodes.node(1).switches.getBotsFillTo()).as("a room has 20 seats").isEqualTo(20);
        assertThat(nodes.node(1).switches.isBotsEnabled()).isFalse();
        assertThat(nodes.node(2).switches).isEqualTo(nodes.node(1).switches);
        poll();
        assertThat(nodes.node(1).switchesSent).as("only when they differ").hasSize(1);

        setting("mode.FFA.enabled", 0);
        poll();
        assertThat(nodes.node(2).switches.getModes()).isEmpty();
    }

    private String roomOf(Answer answer) throws Exception {
        assertThat(answer.getStatus()).as(answer.getBody().toString()).isEqualTo(200);
        return codec.read(answer.text("ticket"), clock.instant()).getRoomId();
    }
}
