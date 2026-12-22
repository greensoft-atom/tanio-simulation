package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.lobby.game.application.CcuHistory;
import io.tanio.test.Answer;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** administration.md §4.5: game-servers, players online, players per minute, kick. */
class AdminGameApiTest extends ApiTest {

    private static final String REASON = "{'reason': 'ticket 77'}";

    @Autowired
    private CcuHistory ccu;

    @Test
    void onlyForAdmins() throws Exception {
        assertThat(get(newAccount(), "/admin/lobby/online").getStatus()).isEqualTo(403);
        assertThat(post(newAccount(), "/admin/lobby/players/5/kick", REASON).getStatus()).isEqualTo(403);
    }

    @Test
    void playersOnlinePerModeAndNode() throws Exception {
        nodes.node(1).room("1-1", 2, 0, 20);
        nodes.node(1).session(501, "1-1", true);
        nodes.node(1).session(502, "1-1", false);
        nodes.node(2).room("2-1", 1, 0, 20);
        nodes.node(2).session(503, "2-1", true);
        poll();

        Answer online = get(ADMIN, "/admin/lobby/online");
        assertThat(online.at("players").asInt()).isEqualTo(3);
        assertThat(online.at("waiting").asInt()).isEqualTo(1);
        assertThat(online.at("byMode.FFA").asInt()).isEqualTo(3);
        assertThat(online.at("byNode.0.players").asInt()).isEqualTo(2);
        assertThat(online.at("byNode.0.bots").asInt()).isEqualTo(3);
        assertThat(online.at("byNode.1.players").asInt()).isEqualTo(1);

        Answer player = get(ADMIN, "/admin/lobby/players/502");
        assertThat(player.at("inGame").asBoolean()).isTrue();
        assertThat(player.at("node").asInt()).isEqualTo(1);
        assertThat(player.text("roomId")).isEqualTo("1-1");
        assertThat(player.at("connected").asBoolean()).isFalse();
        assertThat(get(ADMIN, "/admin/lobby/players/999").at("inGame").asBoolean()).isFalse();
    }

    @Test
    void aTicketShowsAsJoining() throws Exception {
        long account = newAccount();
        assertThat(play(account).getStatus()).isEqualTo(200);
        Answer player = get(ADMIN, "/admin/lobby/players/" + account);
        assertThat(player.at("inGame").asBoolean()).isFalse();
        assertThat(player.at("joining").asBoolean()).isTrue();
        assertThat(get(ADMIN, "/admin/lobby/online").at("players").asInt()).isZero();
    }

    @Test
    void everyNodeWithItsLastStatus() throws Exception {
        nodes.node(1).room("1-1", 4, 1, 20);
        nodes.node(2).down = true;
        poll();
        poll();
        poll();
        Answer rooms = get(ADMIN, "/admin/lobby/rooms");
        assertThat(rooms.at("0.up").asBoolean()).isTrue();
        assertThat(rooms.text("0.wsPath")).isEqualTo("/ws/game/1");
        assertThat(rooms.text("0.status.rooms.0.id")).isEqualTo("1-1");
        assertThat(rooms.at("0.status.rooms.0.held").asInt()).isEqualTo(1);
        assertThat(rooms.text("0.status.switches.modes.0")).isEqualTo("FFA");
        assertThat(rooms.at("1.up").asBoolean()).isFalse();
        assertThat(rooms.at("1.failures").asInt()).isEqualTo(3);
        assertThat(rooms.at("1.status").isNull()).as("the last status before it went down is kept").isFalse();
    }

    @Test
    void playersPerMinute() throws Exception {
        db.update("DELETE FROM ccu_history");
        nodes.node(1).room("1-1", 4, 0, 20);
        nodes.node(2).down = true;
        poll();
        poll();
        poll();
        assertThat(ccu.record()).isEqualTo("1 nodes");
        assertThat(ccu.record()).as("the same minute again").isEqualTo("0 nodes");
        clock.goForward(Duration.ofMinutes(1));
        nodes.node(1).room("1-2", 3, 0, 20);
        poll();
        ccu.record();

        Answer rows = get(ADMIN, "/admin/lobby/ccu?days=1");
        assertThat(rows.getBody()).hasSize(2);
        assertThat(rows.text("0.node")).isEqualTo("game-1");
        assertThat(rows.at("0.players").asInt()).isEqualTo(4);
        assertThat(rows.at("1.players").asInt()).isEqualTo(7);
        assertThat(rows.at("1.rooms").asInt()).isEqualTo(2);
        assertThat(get(ADMIN, "/admin/lobby/ccu?days=40").errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void aKickAsksEveryNodeAndIsInTheAudit() throws Exception {
        nodes.node(2).room("2-1", 1, 0, 20);
        nodes.node(2).session(601, "2-1", true);
        poll();
        Answer kick = post(ADMIN, "/admin/lobby/players/601/kick", REASON);
        assertThat(kick.getStatus()).as(kick.getBody().toString()).isEqualTo(200);
        assertThat(kick.at("found").asBoolean()).isTrue();
        assertThat(kick.at("foundOn.0").asInt()).isEqualTo(2);
        assertThat(nodes.node(1).kicks).containsExactly("601:ADMIN");
        assertThat(nodes.node(2).kicks).containsExactly("601:ADMIN");
        assertThat(get(ADMIN, "/admin/lobby/audit?targetType=ACCOUNT&targetId=601").text("items.0.action")).isEqualTo("PLAYER_KICK");
        assertThat(post(ADMIN, "/admin/lobby/players/601/kick", "{}").errorCode()).as("a reason is needed").isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void theSwitchesAreSettings() throws Exception {
        Answer all = get(ADMIN, "/admin/lobby/settings");
        assertThat(all.getBody().toString()).contains("mode.FFA.enabled", "mode.TEAMS2.enabled", "bots.enabled", "bots.fill-to");
        assertThat(put(ADMIN, "/admin/lobby/settings/bots.fill-to", "{'value': true, 'reason': 'only a test'}").errorCode())
                .isEqualTo("SETTING_WRONG_TYPE");
    }
}
