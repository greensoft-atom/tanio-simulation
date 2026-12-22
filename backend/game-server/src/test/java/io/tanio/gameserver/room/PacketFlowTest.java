package io.tanio.gameserver.room;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.ServerMessage;
import io.tanio.game.protocol.ViewMessages;
import io.tanio.gameserver.world.Tank;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/**
 * Eight players and up to four bots play wildly for three minutes in a small part of the map: they move, aim, fire, pick stats and
 * classes, die, respawn, ask for Resync and connect again; bots join, die and leave. Every packet must read back exactly, and the
 * client model must never meet an id it doesn't know (game-protocol.md §7, §9).
 */
class PacketFlowTest {

    private static final int PLAYERS = 8;

    @Test
    void everyPacketFitsWhatTheClientKnows() {
        RoomKit kit = new RoomKit();
        kit.bots(true, PLAYERS + 4);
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
                    kit.input(room, c, account, 0, 0, 0, false); // a client sends its input also on the death screen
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
            if (tick % 20 == 0) {
                pullBotsIn(room, random);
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
        int botDeaths = 0;
        for (FakeConnection c : connections) {
            botDeaths += botsThatDiedAndLeftInOnePacket(c);
        }
        assertThat(botDeaths).as("bots died and left in the same packet").isGreaterThan(0);
    }

    /** Bots that went far away come back into the middle, so they fight and die there. */
    private static void pullBotsIn(Room room, SplittableRandom random) {
        for (int i = 0; i < room.world().tankIds.size(); i++) {
            Tank tank = room.world().tanks[room.world().tankIds.get(i)];
            if (tank.isBot() && (Math.abs(tank.x) > 50 || Math.abs(tank.z) > 50)) {
                tank.x = random.nextInt(-30, 30);
                tank.z = random.nextInt(-30, 30);
                tank.vx = 0;
                tank.vz = 0;
            }
        }
    }

    /** TankDeath of a bot and its RosterRemove in the same packet: the kill feed can still name it. */
    private static int botsThatDiedAndLeftInOnePacket(FakeConnection c) {
        Set<Integer> bots = new HashSet<>();
        int found = 0;
        for (List<ServerMessage> packet : c.packets) {
            Set<Integer> died = new HashSet<>();
            for (ServerMessage m : packet) {
                if (m instanceof RoomMessages.RosterAdd) {
                    for (RoomMessages.RosterEntry e : ((RoomMessages.RosterAdd) m).getTanks()) {
                        if (e.getAccountId() == 0) {
                            assertThat(e.getFlags() & RoomMessages.RosterEntry.FLAG_BOT).isNotZero();
                            bots.add(e.getTankId());
                        }
                    }
                } else if (m instanceof RoomMessages.TankDeath && bots.contains(((RoomMessages.TankDeath) m).getVictimId())) {
                    died.add(((RoomMessages.TankDeath) m).getVictimId());
                } else if (m instanceof RoomMessages.RosterRemove) {
                    for (int id : ((RoomMessages.RosterRemove) m).getTankIds()) {
                        if (died.contains(id)) {
                            found++;
                        }
                    }
                }
            }
        }
        return found;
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
