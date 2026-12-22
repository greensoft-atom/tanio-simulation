package io.tanio.gameserver.room;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.ServerMessage;
import io.tanio.game.protocol.ViewMessages;
import io.tanio.gameserver.world.Tank;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/**
 * Eight players play wildly for three minutes in a small part of the map: they move, aim, fire, pick stats and classes, die,
 * respawn, ask for Resync and connect again. Every packet must read back exactly, and the client model must never meet an id it
 * doesn't know (game-protocol.md §7, §9).
 */
class PacketFlowTest {

    private static final int PLAYERS = 8;

    @Test
    void everyPacketFitsWhatTheClientKnows() {
        RoomKit kit = new RoomKit();
        Long[] accounts = new Long[PLAYERS];
        for (int i = 0; i < PLAYERS; i++) {
            accounts[i] = 100L + i;
        }
        Room room = kit.newRoom(accounts);
        FakeConnection[] connections = new FakeConnection[PLAYERS];
        SplittableRandom random = new SplittableRandom(7);
        for (int i = 0; i < PLAYERS; i++) {
            connections[i] = kit.join(accounts[i], room);
            Tank tank = kit.tankOf(room, accounts[i]);
            RoomTest.place(room, tank, random.nextInt(-30, 30), random.nextInt(-30, 30));
        }

        int takeovers = 0;
        for (int tick = 0; tick < 3 * 60 * 20; tick++) {
            for (int i = 0; i < PLAYERS; i++) {
                long account = accounts[i];
                FakeConnection c = connections[i];
                Tank tank = kit.tankOf(room, account);
                if (!tank.alive) {
                    if (random.nextInt(40) == 0) {
                        room.command(c, account, new ClientMessage.Respawn());
                    }
                    continue;
                }
                // stay near the middle, so the tanks meet
                int moveX = tank.x > 40 ? -127 : tank.x < -40 ? 127 : random.nextInt(-127, 128);
                int moveZ = tank.z > 40 ? -127 : tank.z < -40 ? 127 : random.nextInt(-127, 128);
                int aim = random.nextBoolean() ? aimAtNearest(room, tank) : random.nextInt(65536);
                kit.input(room, c, account, moveX, moveZ, aim, random.nextInt(3) != 0);
                int dice = random.nextInt(200);
                if (dice < 4) {
                    room.command(c, account, new ClientMessage.AddStat(random.nextInt(8), 1 + random.nextInt(3)));
                } else if (dice < 6) {
                    room.command(c, account, new ClientMessage.ChooseClass(random.nextInt(40)));
                } else if (dice == 6) {
                    room.command(c, account, new ClientMessage.ChooseBuff(random.nextInt(6)));
                } else if (dice == 7) {
                    room.command(c, account, new ClientMessage.Resync());
                } else if (dice == 8) {
                    room.command(c, account, new ClientMessage.Ping(tick));
                } else if (dice == 9 && random.nextInt(10) == 0) {
                    connections[i] = kit.join(account, room); // the same account again: a takeover
                    takeovers++;
                }
            }
            kit.ticks(1);
        }

        int volleys = 0;
        int enters = 0;
        int maxMessages = 0;
        for (FakeConnection c : connections) {
            assertThat(c.closeStatus).isEqualTo(-1);
            volleys += c.all(ViewMessages.Volley.class).size();
            enters += c.all(ViewMessages.TankEnter.class).size();
        }
        for (FakeConnection c : connections) {
            for (List<ServerMessage> packet : c.packets) {
                maxMessages = Math.max(maxMessages, packet.size());
            }
        }
        assertThat(kit.results).as("tanks died").hasSizeGreaterThan(5);
        assertThat(kit.results).allMatch(r -> r.getEndReason().equals("KILLED"));
        assertThat(takeovers).as("players connected again").isGreaterThan(0);
        assertThat(volleys).as("players saw volleys of others").isGreaterThan(100);
        assertThat(enters).as("tanks came into view").isGreaterThan(PLAYERS);
        assertThat(maxMessages).as("messages in one packet").isLessThan(200);
    }

    /** ang16 toward the nearest living tank; up (+z) is 0 and the angle goes clockwise. */
    private static int aimAtNearest(Room room, Tank own) {
        Tank best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i < room.world().tankIds.size(); i++) {
            Tank t = room.world().tanks[room.world().tankIds.get(i)];
            double d = Math.hypot(t.x - own.x, t.z - own.z);
            if (t != own && t.alive && d < bestDistance) {
                best = t;
                bestDistance = d;
            }
        }
        if (best == null) {
            return 0;
        }
        double angle = Math.atan2(best.x - own.x, best.z - own.z);
        return (int) Math.round(angle / (2 * Math.PI) * 65536) & 0xFFFF;
    }
}
