package io.tanio.gameserver.room;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.Values;
import io.tanio.gameserver.world.Bullets;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Bots in a room (realtime-and-rooms.md §8, game-modes.md §5, D129). */
class BotRoomTest {

    private final RoomKit kit = new RoomKit();

    @Test
    void aRoomWithOneHumanFillsUpWithBotsThatTheClientKnows() {
        kit.bots(true, 8);
        Room room = kit.newRoom(42L);
        FakeConnection c = kit.join(42, room);
        int most = 0;
        for (int second = 0; second < 45; second++) {
            kit.seconds(1);
            RoomStatus status = room.status();
            assertThat(status.getHumans() + status.getBots()).isLessThanOrEqualTo(8);
            most = Math.max(most, status.getBots());
        }
        assertThat(most).isEqualTo(7);
        assertThat(c.model.roster.values().stream().filter(account -> account == 0).count()).isEqualTo(bots(room).size());
        assertThat(room.status().getSessions()).hasSize(1);
    }

    @Test
    void whenTheLastHumanLeavesTheBotsLeaveAtOnceAndTheRoomCloses() {
        kit.bots(true, 8);
        Room room = kit.newRoom(42L);
        kit.join(42, room);
        kit.seconds(20);
        assertThat(bots(room)).isNotEmpty();

        assertThat(kit.manager.kick(42, Codes.Kick.ADMIN)).isTrue();
        kit.ticks(1);

        assertThat(room.world().tankCount()).isZero();
        kit.seconds(61);
        assertThat(room.isClosed()).isTrue();
    }

    @Test
    void botsTakeNoSeatAndMakeRoomForHumans() {
        kit.bots(true, 20);
        Room room = kit.newRoom(42L);
        kit.join(42, room);
        kit.seconds(100);
        for (int i = 0; i < 100 && room.world().tankCount() < 20; i++) {
            kit.seconds(1); // bots that died are replaced within 2-5 s
        }
        assertThat(room.world().tankCount()).as("the room is full of bots").isEqualTo(20);
        int botsBefore = bots(room).size();

        assertThat(kit.reserve(room.id(), 43L, 44L, 45L, 46L, 47L).isHeld()).isTrue();
        kit.seconds(10);
        assertThat(bots(room).size()).as("no bot takes a held seat").isLessThanOrEqualTo(botsBefore);
        for (long account = 43; account <= 47; account++) {
            kit.join(account, room);
            assertThat(room.world().tankCount()).isLessThanOrEqualTo(20);
        }
        kit.seconds(5);
        assertThat(room.status().getHumans()).isEqualTo(6);
        assertThat(room.world().tankCount()).isLessThanOrEqualTo(20);
        assertThat(bots(room).size()).as("5 bots made room").isLessThanOrEqualTo(botsBefore - 5);
    }

    @Test
    void aHumanWhoKillsABotCountsABotKillAndTheBotLeaves() {
        kit.bots(true, 2);
        Room room = kit.newRoom(42L);
        FakeConnection c = kit.join(42, room);
        kit.seconds(6);
        Tank human = kit.tankOf(room, 42);
        Tank bot = bots(room).iterator().next();
        RoomTest.place(room, human, 0, 0);
        human.protectedNow = false;
        for (int i = 0; i < 60 && bot.alive; i++) {
            RoomTest.place(room, bot, 0, 12); // in the line of fire, whatever its brain wants
            bot.protectedNow = false;
            bot.health = 1;
            human.health = human.maxHealth; // the bot shoots back
            Bullets bullets = room.world().bullets;
            for (int b = 0; b < bullets.size(); b++) {
                bullets.ended[b] = bullets.ownerId[b] == bot.id; // its bullets would meet ours and wear them down
            }
            bullets.removeEnded();
            kit.input(room, c, 42, 0, 0, Values.ang16(0), true);
            kit.ticks(1);
        }
        assertThat(bot.alive).as("the bot died").isFalse();
        assertThat(human.botKills).isEqualTo(1);
        assertThat(human.kills).isZero();
        assertThat(room.world().tank(bot.id)).as("left at its death").isNull();
        assertThat(c.model.roster).doesNotContainKey(bot.id);
        assertThat(kit.results).as("no result for a bot").isEmpty();
    }

    @Test
    void theSwitchOffLetsNoNewBotJoin() {
        kit.bots(true, 8);
        Room room = kit.newRoom(42L);
        kit.join(42, room);
        kit.seconds(15);
        Set<Integer> before = ids(bots(room));
        assertThat(before).isNotEmpty();

        kit.bots(false, 8);
        kit.seconds(30);

        assertThat(before).containsAll(ids(bots(room)));
    }

    private static Set<Tank> bots(Room room) {
        World world = room.world();
        Set<Tank> bots = new HashSet<>();
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (tank.isBot()) {
                bots.add(tank);
            }
        }
        return bots;
    }

    private static Set<Integer> ids(Set<Tank> tanks) {
        Set<Integer> ids = new HashSet<>();
        for (Tank tank : tanks) {
            ids.add(tank.id);
        }
        return ids;
    }
}
