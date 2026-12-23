package io.tanio.gameserver.room;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.MessageType;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.ServerMessage;
import io.tanio.game.result.LifeResult;
import io.tanio.gameserver.sim.SimKit;
import io.tanio.gameserver.world.Tank;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * A room of Maze (game-modes.md §11, D177): free for all on a map with walls, which the Welcome packet carries right after the
 * Welcome, so that the client can draw them and predict its own tank against them.
 */
class MazeRoomTest {

    private static final ModeRules.Maze MAZE = SimKit.DATA.mode(Mode.MAZE).getMaze();

    private final RoomKit kit = new RoomKit();

    MazeRoomTest() {
        kit.mode = Mode.MAZE;
    }

    @Test
    void theWelcomePacketHasTheWallsAndEveryLifeStartsAwayFromThem() {
        Room room = kit.newRoom(1L, 2L);
        FakeConnection one = kit.join(1L, room);
        FakeConnection two = kit.join(2L, room);

        List<ServerMessage> welcome = one.packets.get(0);
        assertThat(FakeConnection.types(welcome).subList(0, 2)).containsExactly(MessageType.WELCOME, MessageType.WALLS);
        assertThat(one.model.welcome.getMode()).isEqualTo(Mode.MAZE.id());
        assertThat(one.model.welcome.getMapHalfSize()).isEqualTo(160);
        assertThat(one.model.walls.getCellSize()).isEqualTo(20);
        for (int row = 0; row < MAZE.size(); row++) {
            for (int col = 0; col < MAZE.size(); col++) {
                assertThat(two.model.walls.isWall(col, row)).isEqualTo(MAZE.isWall(col, row));
            }
        }
        kit.ticks(2);
        assertThat(one.all(RoomMessages.Walls.class)).as("only in the Welcome packet").hasSize(1);

        Tank a = kit.tankOf(room, 1L);
        Tank b = kit.tankOf(room, 2L);
        for (int life = 0; life < 20; life++) {
            assertThat(room.world().walls.touchesCircle(b.x, b.z, b.radius + 5)).as("life %s", life).isFalse();
            b.protectedNow = false;
            b.health = 0.5;
            a.x = b.x;
            a.z = b.z + a.radius + b.radius - 0.2; // a ram: everybody against everybody, as in FFA
            a.prevX = a.x;
            a.prevZ = a.z;
            a.protectedNow = false;
            a.health = a.maxHealth;
            kit.ticks(1);
            assertThat(b.alive).isFalse();
            room.command(two, 2L, new ClientMessage.Respawn());
            kit.ticks(1);
            assertThat(b.alive).isTrue();
        }
        List<LifeResult> results = kit.resultsOf(2L);
        assertThat(results).hasSize(20);
        assertThat(results).allMatch(r -> r.getMode().equals("MAZE") && r.getTeam() == null);
    }
}
